#!/usr/bin/env python3
"""Prepare the vendored 2048-for-J2ME sources for embedding in MIDPlay.

Upstream Game2048 is a standalone MIDlet. The prepared copy turns it into a
host-driven subapp: MIDPlay owns the MIDlet and the display, while 2048 exposes
open/pause/resume/kill helpers and returns to the host through an exit handler.
Resources are moved to absolute JAR paths because ProGuard repackages classes,
and the RMS store is namespaced so it cannot collide with another app.
"""
import shutil
import sys
from pathlib import Path

HOST_FIELDS = """    private static MIDlet host;
    private static Runnable exitHandler;
    private static Game2048 instance;
    private static volatile boolean active;

"""

HOST_API = """    /** Opens (or resumes) 2048 inside its MIDPlay host. */
    public static void open(final MIDlet app, final Runnable onExit)
    {
        host = app;
        exitHandler = onExit;
        active = true;
        if (instance == null)
        {
            instance = new Game2048();
            instance.startEmbedded();
        }
        else
        {
            instance.resumeEmbedded();
        }
    }

    public static boolean isRunning()
    {
        return active && instance != null && instance.scene != null;
    }

    /** Saves the board and stops the loop without changing the host display. */
    public static void pause()
    {
        if (instance != null)
        {
            instance.pauseEmbedded();
        }
    }

    /** Resumes the loop after the host MIDlet comes back from paused state. */
    public static void resume()
    {
        if (instance != null && instance.scene != null)
        {
            instance.scene.start();
        }
    }

    /** Called by MIDPlay when the whole suite is shutting down. */
    public static void shutdown()
    {
        kill();
    }

    /** Releases all state without touching the host display. */
    public static void kill()
    {
        if (instance != null)
        {
            instance.release();
            instance = null;
        }
        active = false;
        host = null;
        exitHandler = null;
    }

    private void startEmbedded()
    {
        display = Display.getDisplay(host);
        prepareBoard();
        prepareScene();
        if (scene == null)
        {
            release();
            return;
        }
        displayScene();
        loadSettings();
        scene.start();
    }

    private void resumeEmbedded()
    {
        if (scene == null)
        {
            startEmbedded();
            return;
        }
        display = Display.getDisplay(host);
        displayScene();
        scene.start();
    }

    private void pauseEmbedded()
    {
        if (scene != null)
        {
            saveSettings();
            scene.pause();
        }
    }

    private void release()
    {
        if (scene != null)
        {
            saveSettings();
            scene.stop();
        }
        scene = null;
        board = null;
        display = null;
    }
"""

OLD_START = """    /**
     * Metoda vyvolaná při přechodu aplikace do stavu Active.
     */
    public final void startApp()
    {
        display = Display.getDisplay(this);

        prepareBoard();
        prepareScene();
        displayScene();

        loadSettings();

        scene.start();
    }
"""

OLD_PAUSE_DESTROY = """    /**
     * Metoda volaná při přechodu aplikace do stavu Paused. Ta provede de-facto
     * totéž jako by se aplikace vypínala, protože při přepnutí zpět do stavu
     * aktivního je stejně volána metoda {@linkplain #startApp()}, která provede
     * inicializaci aplikace znovu.
     */
    public final void pauseApp()
    {
        destroyApp(false);
    }

    /**
     * Uloží aktuální stav aplikace, umožní uvolnění prostředků a na displej
     * nastaví prázdné nečinné plátno. Tato metoda je volána i při přechodu do
     * stavu Paused.
     * @param unconditional <code>true</code>, pokud jde o bezpodmínečné
     * (nepřerušitelné) vypínání aplikace. Nepoužíváno.
     */
    public final void destroyApp(final boolean unconditional)
    {
        if (scene != null)
        {
            saveSettings();
            display.setCurrent(new EmptyCanvas());
            scene.stop();
            board = null;
            scene = null;
        }
    }
"""

OLD_EXIT = """    private void exit()
    {
        destroyApp(true);
        notifyDestroyed();
    }
"""

NEW_EXIT = """    private void exit()
    {
        Runnable handler = exitHandler;
        kill();
        if (handler != null)
        {
            handler.run();
        }
    }
"""


def replace_once(text, old, new, label):
    if old not in text:
        raise SystemExit("2048 patch failed (%s): pattern not found" % label)
    return text.replace(old, new, 1)


def guard_scene(text, signature, label):
    return replace_once(
        text,
        signature + "\n    {\n",
        signature + "\n    {\n        if (scene == null)\n        {\n            return;\n        }\n",
        label,
    )


def patch_game(text):
    text = text.replace("import javax.microedition.midlet.*;", "import javax.microedition.midlet.MIDlet;")
    text = replace_once(
        text,
        "public final class Game2048 extends MIDlet implements BoardChangeListener, UserActivityListener\n{\n\n    private RecordStore store;",
        "public final class Game2048 implements BoardChangeListener, UserActivityListener\n{\n\n"
        + HOST_FIELDS
        + "    private RecordStore store;",
        "class declaration",
    )
    text = replace_once(text, OLD_START, HOST_API, "startApp")
    text = replace_once(text, OLD_PAUSE_DESTROY, "", "pause/destroy")
    text = replace_once(text, OLD_EXIT, NEW_EXIT, "exit")
    text = replace_once(
        text,
        "    private void saveSettings()\n    {\n        if (openStore())",
        "    private void saveSettings()\n    {\n        if (board == null)\n        {\n            return;\n        }\n        if (openStore())",
        "saveSettings",
    )
    text = text.replace(
        "        scene.updateScore(score);",
        "        if (scene != null)\n        {\n            scene.updateScore(score);\n        }",
    )
    text = text.replace(
        "        scene.updateBest(best);",
        "        if (scene != null)\n        {\n            scene.updateBest(best);\n        }",
    )
    for signature, label in (
        ("    public final void onNumberCreated(final Board board, final int row, final int col, final boolean last)", "onNumberCreated"),
        ("    public final void onNumbersJoined(final Board board, final Movement movement)", "onNumbersJoined"),
        ("    public final void onNumberMoved(final Board board, final Movement movement)", "onNumberMoved"),
        ("    public final void onNumberRemoved(final Board board, final int row, final int col)", "onNumberRemoved"),
        ("    public final void onKeyPressed(final int key)", "onKeyPressed"),
    ):
        text = guard_scene(text, signature, label)
    text = text.replace(
        'RecordStore.openRecordStore("2048", true)',
        'RecordStore.openRecordStore("g2048.state", true)',
    )
    text = text.replace(
        'getResourceAsStream("images/',
        'getResourceAsStream("/g2048/images/',
    )
    return text


def main():
    if len(sys.argv) != 3:
        raise SystemExit("usage: prepare_2048.py <source-dir> <output-dir>")
    source = Path(sys.argv[1])
    output = Path(sys.argv[2])
    game = source / "game2048"
    if not game.is_dir():
        raise SystemExit("2048 source directory not found: %s" % game)

    if output.exists():
        shutil.rmtree(output)
    src_out = output / "src" / "game2048"
    res_out = output / "res"
    src_out.mkdir(parents=True)
    (res_out / "g2048" / "images").mkdir(parents=True)

    for path in game.rglob("*.java"):
        if path.name == "EmptyCanvas.java":
            # Standalone MIDlet used this only to blank the screen on shutdown;
            # the embedded host owns the display.
            continue
        rel = path.relative_to(game)
        target = src_out / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        text = path.read_text(encoding="utf-8")
        if path.name == "Game2048.java":
            text = patch_game(text)
        else:
            text = text.replace('getResourceAsStream("images/', 'getResourceAsStream("/g2048/images/')
        target.write_text(text, encoding="utf-8")

    images_src = game / "scene" / "images"
    for path in images_src.rglob("*.png"):
        target = res_out / "g2048" / "images" / path.relative_to(images_src)
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(path, target)
    shutil.copy2(game / "icon.png", res_out / "2048.png")
    print("prepared 2048 sources and resources in %s" % output)


if __name__ == "__main__":
    main()
