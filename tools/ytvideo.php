<?php
/*
 * Experimental YouTube -> 3GP transcoder for MIDPlay.
 *
 * The MIDPlay client sends the YouTube video id. The script downloads the MP4 that
 * S60Tube exposes, converts a short segment to H.263/AAC inside a 3GP container and
 * serves the cached result with HTTP Range support so the J2ME player can seek.
 *
 * This file is intentionally self-contained: it only needs ffmpeg on the server.
 */

declare(strict_types=1);

// Transcoding waits for ffmpeg, which may run for a while on slow servers.
@set_time_limit(300);

const YTVIDEO_CACHE = '/tmp/ytvideo/cache';
const YTVIDEO_DEMO = '/tmp/ytvideo/sample.mp4';
const YTVIDEO_SOURCE = 'http://s60tube.io.vn/videoplayback?v=';
const YTVIDEO_VERSION = '1';

function ytvideo_fail(int $status, string $message): void
{
    http_response_code($status);
    header('Content-Type: text/plain; charset=utf-8');
    header('Cache-Control: no-store');
    echo $message . "\n";
    exit;
}

function ytvideo_serve(string $file): void
{
    $size = filesize($file);
    if ($size === false || $size <= 0) {
        ytvideo_fail(500, 'empty video file');
    }

    $start = 0;
    $end = $size - 1;
    $partial = false;
    if (isset($_SERVER['HTTP_RANGE'])
        && preg_match('/^bytes=(\d*)-(\d*)$/', trim((string) $_SERVER['HTTP_RANGE']), $m)) {
        if ($m[1] !== '') {
            $start = (int) $m[1];
        }
        if ($m[2] !== '') {
            $end = (int) $m[2];
        }
        if ($m[1] === '' && $m[2] !== '') {
            $start = max(0, $size - (int) $m[2]);
        }
        if ($start > $end || $start >= $size) {
            header('Content-Range: bytes */' . $size);
            ytvideo_fail(416, 'range not satisfiable');
        }
        $end = min($end, $size - 1);
        $partial = true;
    }

    header('Content-Type: video/3gpp');
    header('Accept-Ranges: bytes');
    header('Content-Disposition: inline; filename="video.3gp"');
    header('Cache-Control: public, max-age=86400');
    header('X-Content-Type-Options: nosniff');
    header('Content-Length: ' . ($end - $start + 1));
    if ($partial) {
        http_response_code(206);
        header('Content-Range: bytes ' . $start . '-' . $end . '/' . $size);
    } else {
        http_response_code(200);
    }

    if (($_SERVER['REQUEST_METHOD'] ?? 'GET') === 'HEAD') {
        return;
    }

    $handle = fopen($file, 'rb');
    if ($handle === false) {
        return;
    }
    fseek($handle, $start);
    $remaining = $end - $start + 1;
    while ($remaining > 0 && !feof($handle)) {
        $chunk = fread($handle, min(65536, $remaining));
        if ($chunk === false || $chunk === '') {
            break;
        }
        echo $chunk;
        $remaining -= strlen($chunk);
    }
    fclose($handle);
}

if (isset($_GET['ping'])) {
    header('Content-Type: application/json');
    header('Cache-Control: no-store');
    echo json_encode([
        'ok' => true,
        'version' => YTVIDEO_VERSION,
        'ffmpeg' => is_file('/usr/bin/ffmpeg'),
        'source' => YTVIDEO_SOURCE,
    ]);
    exit;
}

$id = isset($_GET['v']) ? trim((string) $_GET['v']) : '';
$demo = isset($_GET['demo']) && $_GET['demo'] === '1';
$start = isset($_GET['t']) ? max(0, min(3600, (int) $_GET['t'])) : 0;
$duration = isset($_GET['d']) ? max(10, min(180, (int) $_GET['d'])) : 120;

if ($demo) {
    // The demo clip is generated on first use so the image does not need to ship a binary.
    if (!is_file(YTVIDEO_DEMO) || filesize(YTVIDEO_DEMO) < 1000) {
        @mkdir(dirname(YTVIDEO_DEMO), 0777, true);
        $generate = '/usr/bin/ffmpeg -hide_banner -loglevel error -y'
            . ' -f lavfi -i testsrc2=size=320x240:rate=15'
            . ' -f lavfi -i sine=frequency=440:sample_rate=44100'
            . ' -t 15 -c:v mpeg4 -q:v 5 -c:a aac -b:a 64k '
            . escapeshellarg(YTVIDEO_DEMO) . ' 2>&1';
        $generateOutput = [];
        $generateCode = 1;
        exec($generate, $generateOutput, $generateCode);
        if ($generateCode !== 0) {
            ytvideo_fail(500, 'could not build demo clip');
        }
    }
    $source = YTVIDEO_DEMO;
    $cacheKey = 'demo-' . $start . '-' . $duration;
} elseif (preg_match('/^[A-Za-z0-9_-]{6,20}$/', $id) === 1) {
    $source = YTVIDEO_SOURCE . rawurlencode($id);
    $cacheKey = $id . '-' . $start . '-' . $duration;
} else {
    ytvideo_fail(400, 'missing or invalid video id');
}

if (!is_dir(YTVIDEO_CACHE)) {
    @mkdir(YTVIDEO_CACHE, 0777, true);
}
$target = YTVIDEO_CACHE . '/' . sha1($cacheKey . '|' . YTVIDEO_VERSION) . '.3gp';

if (is_file($target) && filesize($target) > 0) {
    ytvideo_serve($target);
    exit;
}

$lockPath = $target . '.lock';
$lock = @fopen($lockPath, 'c');
if ($lock === false) {
    ytvideo_fail(500, 'cache is not writable');
}

// Another request may already be building the same video. Wait for it instead of
// launching a second ffmpeg; the player shows its loading screen during this time.
$deadline = microtime(true) + 50.0;
$locked = false;
while (microtime(true) < $deadline) {
    if (flock($lock, LOCK_EX | LOCK_NB)) {
        $locked = true;
        break;
    }
    usleep(250000);
}
if (!$locked) {
    fclose($lock);
    ytvideo_fail(503, 'video is being prepared');
}

if (is_file($target) && filesize($target) > 0) {
    flock($lock, LOCK_UN);
    fclose($lock);
    ytvideo_serve($target);
    exit;
}

$tmp = $target . '.' . getmypid() . '.tmp';
$filter = 'scale=176:144:force_original_aspect_ratio=decrease,pad=176:144:(ow-iw)/2:(oh-ih)/2:black';
$command = '/usr/bin/ffmpeg -hide_banner -loglevel error -nostdin -y'
    . ' -rw_timeout 30000000'
    . ($start > 0 ? ' -ss ' . $start : '')
    . ' -i ' . escapeshellarg($source)
    . ' -t ' . $duration
    . ' -vf ' . escapeshellarg($filter)
    . ' -r 12 -c:v h263 -b:v 96k -maxrate 128k -bufsize 256k -g 24'
    . ' -c:a aac -profile:a aac_low -b:a 24k -ar 22050 -ac 1'
    . ' -movflags +faststart -f 3gp ' . escapeshellarg($tmp)
    . ' 2>&1';

$output = [];
$code = 1;
exec($command, $output, $code);
$log = implode("\n", array_slice($output, -20));
@file_put_contents('/tmp/ytvideo/last_error.log', date('c') . "\n" . $command . "\n" . $log . "\n\n", FILE_APPEND);

if ($code !== 0 || !is_file($tmp) || filesize($tmp) < 1000) {
    @unlink($tmp);
    flock($lock, LOCK_UN);
    fclose($lock);
    ytvideo_fail(502, 'video source unavailable');
}

@rename($tmp, $target);
@chmod($target, 0644);
flock($lock, LOCK_UN);
fclose($lock);
@unlink($lockPath);

ytvideo_serve($target);
