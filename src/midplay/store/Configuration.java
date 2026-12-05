package midplay.store;

import java.io.IOException;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import midplay.ui.Theme;
import midplay.util.Utils;

public class Configuration {
  public static final int ALERT_TIMEOUT = 2000;
  public static final String SORT_ICON = "→ ";
  public static final String VISIBILITY_ICON = "[x] ";
  public static final String HIDDEN_ICON = "[  ] ";

  public static final String STORAGE_MENU = "storage.menu";
  public static final String STORAGE_SETTINGS = "storage.settings";
  public static final String STORAGE_FAVORITES = "storage.favorites";
  public static final String STORAGE_TRACKS = "storage.tracks";
  public static final String STORAGE_LAST_SESSION = "storage.last_session";
  public static final String STORAGE_RECENT = "storage.recent";
  public static final String STORAGE_DOWNLOADS = "storage.downloads";
  public static final String STORAGE_DOWNLOADS_BACKUP = "storage.downloads.bak";
  public static final String STORAGE_NOTES = "storage.notes";
  public static final String STORAGE_TASKS = "storage.tasks";
  public static final String STORAGE_AB_LOOPS = "storage.ab_loops";

  public static final String DEFAULT_DOWNLOAD_PATH = "file:///SDCard/MIDPlay/Downloads/";
  public static final String DEFAULT_WATTPAD_PATH = "file:///SDCard/MIDPlay/Wattpad/";
  public static final String DEFAULT_PINTEREST_PATH = "file:///SDCard/MIDPlay/Pinterest/";
  public static final String DEFAULT_REDDIT_PATH = "file:///SDCard/MIDPlay/Reddit/";
  public static final String DEFAULT_BLUESKY_PATH = "file:///SDCard/MIDPlay/Bluesky/";

  public static final String MENU_SEARCH = "menu.search";
  public static final String MENU_FAVORITES = "menu.favorites";
  public static final String MENU_DISCOVER_PLAYLISTS = "menu.discover_playlists";
  public static final String MENU_SETTINGS = "menu.settings";
  public static final String MENU_ABOUT = "menu.about";
  public static final String MENU_RECENT = "menu.recent";
  public static final String MENU_EQUALIZER = "menu.equalizer";
  public static final String MENU_DOWNLOADS = "menu.downloads";
  public static final String MENU_FILES = "menu.files";
  public static final String MENU_MPGRAM = "menu.mpgram";
  public static final String MENU_GITHUB = "menu.github";
  public static final String MENU_DISCORD = "menu.discord";
  public static final String MENU_DISCOFI = "menu.discofi";
  public static final String MENU_OPENTTY = "menu.opentty";
  public static final String MENU_OPEN_URI = "menu.open_uri";
  public static final String MENU_NOTES = "menu.notes";
  public static final String MENU_TASKS = "menu.tasks";
  public static final String MENU_NOW_PLAYING = "menu.now_playing";
  public static final String MENU_WATTPAD = "menu.wattpad";
  public static final String MENU_PINTEREST = "menu.pinterest";
  public static final String MENU_REDDIT = "menu.reddit";
  public static final String MENU_BLUESKY = "menu.bluesky";
  public static final String MENU_YOUTUBE = "menu.youtube";
  public static final String MENU_TELEPROMPTER = "menu.teleprompter";

  /** S60Tube renders YouTube search and opens audio/video streams over plain HTTP. */
  public static final String DEFAULT_YOUTUBE_URL = "http://s60tube.io.vn";

  /**
   * Country used by the S60Tube search API. Empty means the site default; otherwise it is an ISO
   * 3166-1 alpha-2 code such as {@code BR}. The public HTML search ignores this, so MIDPlay reads
   * the JSON search endpoint instead.
   */
  public static final String DEFAULT_YOUTUBE_REGION = "";

  /** Countries offered in the YouTube settings, paired with {@link #YOUTUBE_REGION_NAMES}. */
  public static final String[] YOUTUBE_REGION_CODES = {
    "",
    "BR",
    "US",
    "PT",
    "GB",
    "ES",
    "MX",
    "AR",
    "DE",
    "FR",
    "IT",
    "CA",
    "AU",
    "IN",
    "JP"
  };

  /** Display names for {@link #YOUTUBE_REGION_CODES}; index 0 is replaced by a translated label. */
  public static final String[] YOUTUBE_REGION_NAMES = {
    "",
    "Brasil",
    "United States",
    "Portugal",
    "United Kingdom",
    "España",
    "México",
    "Argentina",
    "Deutschland",
    "France",
    "Italia",
    "Canada",
    "Australia",
    "India",
    "Japan"
  };

  public static final String DEFAULT_HTTP_PROXY = "http://opentty.fun/proxy.php";

  public static final String DEFAULT_PINTEREST_API_URL = "http://opentty.fun/pinterest.php";
  public static final String DEFAULT_PINTEREST_IMAGE_PROXY = "http://opentty.fun/proxy.php?url=";
  public static final int DEFAULT_PINTEREST_PINS_PER_PAGE = 20;
  public static final int PINTEREST_PINS_PER_PAGE_MIN = 1;
  public static final int PINTEREST_PINS_PER_PAGE_MAX = 25;
  public static final int DEFAULT_PINTEREST_THUMBNAILS = 12;
  public static final int PINTEREST_THUMBNAILS_MIN = 1;
  public static final int PINTEREST_THUMBNAILS_MAX = 50;

  public static final String DEFAULT_REDDIT_API_URL = "http://opentty.fun/reddit.php";
  public static final String DEFAULT_REDDIT_IMAGE_PROXY = "http://opentty.fun/proxy.php?url=";
  public static final String DEFAULT_BLUESKY_API_URL = "http://opentty.fun/bsky.php";
  public static final String DEFAULT_BLUESKY_IMAGE_PROXY = "http://opentty.fun/proxy.php?url=";
  public static final int DEFAULT_BLUESKY_POSTS_PER_PAGE = 20;
  public static final int BLUESKY_POSTS_PER_PAGE_MIN = 1;
  public static final int BLUESKY_POSTS_PER_PAGE_MAX = 25;
  public static final String DEFAULT_YOUTUBE_IMAGE_PROXY = "http://opentty.fun/proxy.php?url=";
  public static final int DEFAULT_REDDIT_POSTS_PER_PAGE = 20;
  public static final int REDDIT_POSTS_PER_PAGE_MIN = 1;
  public static final int REDDIT_POSTS_PER_PAGE_MAX = 25;

  public static final String DEFAULT_LYRICS_API_URL = "http://opentty.fun/lyrics.php";
  public static final String DEFAULT_TRANSLATE_URL = "http://opentty.fun/translate.php";
  public static final String DEFAULT_SPEEDTEST_URL = "http://opentty.fun/speedtest.php";

  /**
   * Hosts whose song pages are recognized by the Open... screen and by links shared in subapps.
   * Add a host here to make its links open inside MIDPlay; letras.mus.br pages use their exact path,
   * the other providers are searched by the artist/title taken from the URL.
   */
  public static final String[] LYRICS_LINK_HOSTS = {
    "letras.mus.br",
    "letras.com.br",
    "vagalume.com.br",
    "genius.com",
    "musixmatch.com",
    "lyricstranslate.com"
  };

  public static final int REDDIT_TRANSLATE_OFF = 0;
  public static final int REDDIT_TRANSLATE_ON = 1;
  public static final int DEFAULT_REDDIT_AUTO_TRANSLATE = REDDIT_TRANSLATE_OFF;

  public static final int ECONOMY_MODE_OFF = 0;
  public static final int ECONOMY_MODE_ON = 1;

  public static final int DEFAULT_WATTPAD_PAGE_CHARS = 2000;
  public static final int WATTPAD_PAGE_CHARS_MIN = 500;
  public static final int WATTPAD_PAGE_CHARS_MAX = 20000;

  public static final int WATTPAD_MATURE_OFF = 0;
  public static final int WATTPAD_MATURE_ON = 1;

  public static final String SERVICE_NCT = "NCT";
  public static final String SERVICE_SOUNDCLD = "SoundCloud";
  public static final String SERVICE_YTMUSIC = "YTMusic";
  public static final String SERVICE_SPOTIFY = "Spotify";
  public static final String[] ALL_SERVICES = {
    SERVICE_NCT, SERVICE_SOUNDCLD, SERVICE_YTMUSIC, SERVICE_SPOTIFY
  };

  public static final String THEME_LIGHT = "light";
  public static final String THEME_DARK = "dark";
  public static final String[] ALL_THEME_MODES = {THEME_LIGHT, THEME_DARK};

  public static final String[] THEME_COLOR_NAMES = {
    "Purple", "Blue", "Green", "Red", "Orange", "Pink", "Teal", "Indigo",
    "Cyan", "Amber", "Brown", "Grey", "Lime", "Deep Purple", "Light Blue", "Yellow"
  };
  public static final int[] THEME_COLORS = {
    0x65558F, 0x1976D2, 0x388E3C, 0xD32F2F,
    0xF57C00, 0xC2185B, 0x00796B, 0x303F9F,
    0x00BCD4, 0xFFC107, 0x795548, 0x607D8B,
    0x8BC34A, 0x512DA8, 0x03A9F4, 0xFFEB3B
  };

  public static final String QUALITY_128 = "128kbps";
  public static final String QUALITY_320 = "320kbps";
  public static final String[] ALL_QUALITIES = {QUALITY_128, QUALITY_320};

  /**
   * Where thumbnails and sprite sheets are fetched from. The S60Tube backend is
   * the default; OpenTTY runs the same two endpoints locally (s60img) for when
   * the upstream image service is down.
   */
  public static final String IMAGE_PROXY_S60TUBE = "s60tube.io.vn";
  public static final String IMAGE_PROXY_OPENTTY = "opentty.fun";
  public static final String[] ALL_IMAGE_PROXIES = {IMAGE_PROXY_S60TUBE, IMAGE_PROXY_OPENTTY};
  public static final String DEFAULT_IMAGE_PROXY = IMAGE_PROXY_S60TUBE;
  public static final String OPENTTY_IMAGE_SERVICE_URL = "http://opentty.fun/s60img";

  public static final String SEARCH_PLAYLIST = "media.playlist";
  public static final String SEARCH_ALBUM = "media.album";
  public static final String SEARCH_TRACK = "media.track";
  public static final String[] ALL_SEARCH_TYPES = {SEARCH_PLAYLIST, SEARCH_ALBUM, SEARCH_TRACK};

  public static final int AUTO_UPDATE_DISABLED = 0;
  public static final int AUTO_UPDATE_ENABLED = 1;

  public static final int SAVE_LAST_SESSION_OFF = 0;
  public static final int SAVE_LAST_SESSION_ON = 1;
  public static final int MPGRAM_AUTO_LOGIN_OFF = 0;
  public static final int MPGRAM_AUTO_LOGIN_ON = 1;
  public static final int DISCORD_AUTO_PREPARE_OFF = 0;
  public static final int DISCORD_AUTO_PREPARE_ON = 1;

  public static final String PLAYER_METHOD_PASS_INPUTSTREAM = "pass_inputstream";
  public static final String PLAYER_METHOD_PASS_URL = "pass_url";
  public static final String[] ALL_PLAYER_METHODS = {
    PLAYER_METHOD_PASS_INPUTSTREAM, PLAYER_METHOD_PASS_URL
  };

  public static final int PLAYER_MAX_VOLUME = 100;
  public static final int PLAYER_REPEAT_OFF = 0;
  public static final int PLAYER_REPEAT_ONE = 1;
  public static final int PLAYER_REPEAT_ALL = 2;
  public static final int PLAYER_SHUFFLE_OFF = 0;
  public static final int PLAYER_SHUFFLE_ON = 1;
  public static final int QUEUE_MAX_SIZE = 120;

  public static final String PLAYER_STATUS_STOPPED = "player.status.stopped";
  public static final String PLAYER_STATUS_PLAYING = "player.status.playing";
  public static final String PLAYER_STATUS_PAUSED = "player.status.paused";
  public static final String PLAYER_STATUS_LOADING = "player.status.loading";
  public static final String PLAYER_STATUS_FINISHED = "player.status.finished";
  public static final String PLAYER_STATUS_READY = "player.status.ready";

  public static final int BLACKBERRY_WIFI_OFF = 0;
  public static final int BLACKBERRY_WIFI_ON = 1;

  public static final int THUMBNAILS_OFF = 0;
  public static final int THUMBNAILS_ON = 1;

  public static final int AB_LOOP_FEATURE_OFF = 0;
  public static final int AB_LOOP_FEATURE_ON = 1;

  public static final int ANONYMOUS_MODE_OFF = 0;
  public static final int ANONYMOUS_MODE_ON = 1;

  public static final int PROXY_HTTPS_LINKS_OFF = 0;
  public static final int PROXY_HTTPS_LINKS_ON = 1;

  public static Image folderIcon;
  public static Image musicIcon;
  public static Image searchIcon;
  public static Image favoriteIcon;
  public static Image playlistIcon;
  public static Image settingsIcon;
  public static Image infoIcon;
  public static Image recentIcon;
  public static Image equalizerIcon;
  public static Image mpgramIcon;
  public static Image githubIcon;
  public static Image openttyIcon;
  public static Image discordIcon;
  public static Image discofiIcon;
  public static Image notesIcon;
  public static Image tasksIcon;
  public static Image wattpadIcon;
  public static Image pinterestIcon;
  public static Image redditIcon;
  public static Image blueskyIcon;
  public static Image youtubeIcon;
  public static Image fileExplorerIcon;
  public static Image folderBadgeIcon;
  public static Image musicBadgeIcon;

  public static Image playIcon;
  public static Image pauseIcon;
  public static Image playDimIcon;
  public static Image nextIcon;
  public static Image prevIcon;
  public static Image repeatIcon;
  public static Image repeatOffIcon;
  public static Image repeatOneIcon;
  public static Image shuffleIcon;
  public static Image shuffleOffIcon;
  public static Image nextDimIcon;
  public static Image prevDimIcon;

  private static final int ICON_CELL = 42;
  private static final int ICON_COLS = 4;
  private static final int BADGE_SIZE = 24;
  private static Image iconSheet;

  public static void loadIcons() throws IOException {
    iconSheet = Image.createImage("/icons.png");

    folderIcon = region(0, 42, 40);
    musicIcon = region(1, 36, 36);
    searchIcon = region(2, 36, 33);
    favoriteIcon = region(3, 36, 36);
    playlistIcon = region(4, 36, 36);
    settingsIcon = region(5, 36, 36);
    infoIcon = region(6, 36, 36);
    recentIcon = region(7, 36, 36);
    equalizerIcon = region(8, 36, 36);
    mpgramIcon = Utils.resizeImageToFit(Image.createImage("/m.png"), 36, 36);
    githubIcon = Utils.resizeImageToFit(Image.createImage("/g.png"), 36, 36);
    openttyIcon = Utils.resizeImageToFit(Image.createImage("/opentty.png"), 36, 36);
    discordIcon = Utils.resizeImageToFit(Image.createImage("/discord.png"), 36, 36);
    discofiIcon = discordIcon;
    notesIcon = createNotesIcon();
    tasksIcon = createTasksIcon();
    wattpadIcon = Utils.resizeImageToFit(Image.createImage("/wattpad.png"), 36, 36);
    pinterestIcon = Utils.resizeImageToFit(Image.createImage("/pinterest.png"), 36, 36);
    redditIcon = Utils.resizeImageToFit(Image.createImage("/reddit.png"), 36, 36);
    blueskyIcon = createBlueskyIcon();
    youtubeIcon = createYoutubeIcon();
    fileExplorerIcon = createFileExplorerIcon();

    folderBadgeIcon = Utils.resizeImageToFit(folderIcon, BADGE_SIZE, BADGE_SIZE);
    musicBadgeIcon = Utils.resizeImageToFit(musicIcon, BADGE_SIZE, BADGE_SIZE);

    loadPlayerIcons();
  }

  private static Image createBlueskyIcon() {
    Image image = Image.createImage(36, 36);
    Graphics graphics = image.getGraphics();
    // Simple blue sky badge with a white butterfly mark.
    graphics.setColor(0x0A6FD6);
    graphics.fillRoundRect(2, 4, 32, 28, 8, 8);
    graphics.setColor(0x7FC6FF);
    graphics.fillRoundRect(3, 5, 30, 10, 8, 8);
    graphics.setColor(0xFFFFFF);
    graphics.fillArc(7, 12, 10, 10, 20, 220);
    graphics.fillArc(19, 12, 10, 10, 300, 220);
    graphics.fillTriangle(18, 20, 14, 28, 22, 28);
    graphics.setColor(0xDDF2FF);
    graphics.drawLine(18, 18, 18, 27);
    return image;
  }

  private static Image createYoutubeIcon() {
    Image image = Image.createImage(36, 36);
    Graphics graphics = image.getGraphics();
    // Red player badge with a white play triangle.
    graphics.setColor(0x9E0000);
    graphics.fillRoundRect(2, 6, 32, 24, 7, 7);
    graphics.setColor(0xD90000);
    graphics.fillRoundRect(3, 5, 30, 24, 7, 7);
    graphics.setColor(0xFFFFFF);
    graphics.fillTriangle(15, 12, 15, 23, 25, 17);
    return image;
  }

  private static Image createNotesIcon() {
    Image image = Image.createImage(36, 36);
    Graphics graphics = image.getGraphics();
    // Paper shadow and page silhouette.
    graphics.setColor(0x243447);
    graphics.fillRoundRect(7, 5, 23, 29, 3, 3);
    graphics.setColor(0xF4F7FB);
    graphics.fillRoundRect(5, 3, 23, 29, 3, 3);
    graphics.setColor(0x52708F);
    graphics.drawRoundRect(5, 3, 23, 29, 3, 3);
    // Folded corner.
    graphics.setColor(0xDCE6F0);
    graphics.fillTriangle(20, 4, 27, 11, 20, 11);
    graphics.setColor(0x52708F);
    graphics.drawLine(20, 4, 20, 11);
    graphics.drawLine(20, 11, 27, 11);
    // Text lines and writing pencil.
    graphics.setColor(0x4B83B5);
    graphics.fillRect(9, 14, 14, 2);
    graphics.fillRect(9, 19, 12, 2);
    graphics.fillRect(9, 24, 9, 2);
    graphics.setColor(0xF0A83A);
    graphics.drawLine(19, 29, 29, 19);
    graphics.drawLine(20, 30, 30, 20);
    graphics.setColor(0xD37C35);
    graphics.drawLine(29, 19, 30, 20);
    return image;
  }

  private static Image createTasksIcon() {
    Image image = Image.createImage(36, 36);
    Graphics graphics = image.getGraphics();
    // Clipboard board with a rounded clip at the top.
    graphics.setColor(0x243447);
    graphics.fillRoundRect(6, 6, 25, 28, 4, 4);
    graphics.setColor(0xF4F7FB);
    graphics.fillRoundRect(4, 4, 25, 28, 4, 4);
    graphics.setColor(0x52708F);
    graphics.drawRoundRect(4, 4, 25, 28, 4, 4);
    graphics.setColor(0x4B83B5);
    graphics.fillRoundRect(11, 1, 11, 7, 3, 3);
    graphics.setColor(0xF4F7FB);
    graphics.fillRect(14, 3, 5, 3);
    // Checklist rows with one ticked item.
    graphics.setColor(0x52708F);
    graphics.drawRect(8, 12, 6, 6);
    graphics.drawRect(8, 19, 6, 6);
    graphics.drawRect(8, 26, 6, 6);
    graphics.setColor(0x43A047);
    graphics.drawLine(9, 15, 10, 17);
    graphics.drawLine(10, 17, 13, 13);
    graphics.setColor(0x4B83B5);
    graphics.fillRect(17, 14, 10, 2);
    graphics.fillRect(17, 21, 8, 2);
    graphics.fillRect(17, 28, 9, 2);
    return image;
  }

  private static Image createFileExplorerIcon() {
    Image image = Image.createImage(36, 36);
    Graphics graphics = image.getGraphics();
    // Distinct folder silhouette with a visible tab and blue front panel.
    graphics.setColor(0xB97920);
    graphics.fillRoundRect(3, 11, 30, 21, 4, 4);
    graphics.setColor(0xE7A832);
    graphics.fillRoundRect(4, 8, 15, 8, 3, 3);
    graphics.setColor(0xF4C65E);
    graphics.fillRoundRect(3, 12, 30, 18, 4, 4);
    graphics.setColor(0x397DB5);
    graphics.fillRoundRect(7, 16, 22, 12, 2, 2);
    graphics.setColor(0xDCEEFF);
    graphics.fillRect(10, 19, 10, 2);
    graphics.fillRect(10, 23, 7, 2);
    // Small magnifier indicates browsing/searching files.
    graphics.setColor(0xFFFFFF);
    graphics.drawArc(20, 3, 10, 10, 0, 360);
    graphics.drawLine(28, 12, 33, 17);
    graphics.setColor(0x376B93);
    graphics.drawArc(21, 4, 8, 8, 0, 360);
    graphics.drawLine(28, 11, 32, 15);
    return image;
  }

  public static void loadPlayerIcons() {
    int activeIconColor = Theme.getPrimaryColor();
    int inactiveIconColor = Theme.getOutlineColor();

    playIcon = tintedRegion(9, 32, 32, activeIconColor);
    pauseIcon = tintedRegion(10, 32, 32, activeIconColor);
    nextIcon = tintedRegion(11, 32, 32, activeIconColor);
    prevIcon = tintedRegion(12, 32, 32, activeIconColor);
    repeatIcon = tintedRegion(13, 20, 20, activeIconColor);
    repeatOneIcon = tintedRegion(14, 20, 20, activeIconColor);
    shuffleIcon = tintedRegion(15, 20, 20, activeIconColor);

    repeatOffIcon = Utils.applyColor(repeatIcon, inactiveIconColor);
    shuffleOffIcon = Utils.applyColor(shuffleIcon, inactiveIconColor);
    playDimIcon = Utils.applyColor(playIcon, inactiveIconColor);
    nextDimIcon = Utils.applyColor(nextIcon, inactiveIconColor);
    prevDimIcon = Utils.applyColor(prevIcon, inactiveIconColor);
  }

  private static Image region(int index, int w, int h) {
    int x = (index % ICON_COLS) * ICON_CELL;
    int y = (index / ICON_COLS) * ICON_CELL;
    return Image.createImage(iconSheet, x, y, w, h, 0);
  }

  private static Image tintedRegion(int index, int w, int h, int color) {
    return Utils.applyColor(region(index, w, h), color);
  }

  private Configuration() {}
}