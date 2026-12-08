package midplay.net;

import cc.nnproject.json.JSON;
import cc.nnproject.json.JSONArray;
import cc.nnproject.json.JSONObject;
import java.util.Vector;
import midplay.store.Configuration;
import midplay.store.PinterestAccountsManager;
import midplay.store.SettingsManager;
import midplay.util.Lang;
import midplay.util.Utils;

/**
 * URLs, compact row indexes and JSON parsing for the Pinterest proxy at
 * {@code http://opentty.fun/pinterest.php}. Images are always fetched through
 * {@code http://opentty.fun/proxy.php} so old MIDP devices never need to open an
 * HTTPS connection directly.
 */
public final class PinterestApi {
  /** Compact pin row indexes (the proxy uses these short names to save bandwidth). */
  public static final int PIN_ID = 0;
  public static final int PIN_TITLE = 1;
  public static final int PIN_DESCRIPTION = 2;
  public static final int PIN_IMAGE = 3;
  public static final int PIN_IMAGE_LARGE = 4;
  public static final int PIN_USER_NAME = 5;
  public static final int PIN_USER = 6;
  public static final int PIN_BOARD_NAME = 7;
  public static final int PIN_BOARD_USER = 8;
  public static final int PIN_BOARD_SLUG = 9;
  public static final int PIN_CREATED = 10;
  public static final int PIN_COMMENT_COUNT = 11;
  public static final int PIN_REACTION_COUNT = 12;
  public static final int PIN_AGGREGATED_ID = 13;
  public static final int PIN_LIKED = 14;
  public static final int PIN_SIZE = 15;

  /** Compact board row indexes. */
  public static final int BOARD_ID = 0;
  public static final int BOARD_NAME = 1;
  public static final int BOARD_DESCRIPTION = 2;
  public static final int BOARD_COVER = 3;
  public static final int BOARD_USER = 4;
  public static final int BOARD_SLUG = 5;
  public static final int BOARD_PIN_COUNT = 6;
  public static final int BOARD_FOLLOWER_COUNT = 7;
  public static final int BOARD_SIZE = 8;

  /** Compact user row indexes. */
  public static final int USER_USERNAME = 0;
  public static final int USER_NAME = 1;
  public static final int USER_ABOUT = 2;
  public static final int USER_IMAGE = 3;
  public static final int USER_FOLLOWERS = 4;
  public static final int USER_PIN_COUNT = 5;
  public static final int USER_BOARD_COUNT = 6;
  public static final int USER_SIZE = 7;

  private PinterestApi() {}

  /** How many thumbnails to prefetch for the current list (Settings &gt; Pinterest). */
  public static int maxThumbnails() {
    return SettingsManager.getInstance().getPinterestThumbnails();
  }

  private static int pageSize() {
    return SettingsManager.getInstance().getPinterestPinsPerPage();
  }

  private static String apiBase() {
    String base = SettingsManager.getInstance().getPinterestApiUrl();
    if (base == null || base.length() == 0) {
      base = Configuration.DEFAULT_PINTEREST_API_URL;
    }
    int hash = base.indexOf('#');
    if (hash >= 0) {
      base = base.substring(0, hash);
    }
    return base;
  }

  private static String apiQuery(String params) {
    String base = apiBase();
    return base + (base.indexOf('?') >= 0 ? "&" : "?") + params;
  }

  public static String searchPinsUrl(String query, String bookmark) {
    return searchUrl(query, "pins", bookmark);
  }

  public static String searchBoardsUrl(String query, String bookmark) {
    return searchUrl(query, "boards", bookmark);
  }

  private static String searchUrl(String query, String scope, String bookmark) {
    StringBuffer url =
        new StringBuffer(apiQuery("op=search&scope=" + scope + "&n=" + pageSize()));
    url.append("&q=").append(Utils.urlEncode(query));
    appendToken(url);
    appendBookmark(url, bookmark);
    return url.toString();
  }

  public static String userUrl(String username) {
    StringBuffer url = new StringBuffer(apiQuery("op=user&u=" + Utils.urlEncode(username)));
    appendToken(url);
    return url.toString();
  }

  /** Pin detail by numeric id; ids with a non-numeric prefix are rejected by the proxy. */
  public static String pinUrl(String id) {
    StringBuffer url = new StringBuffer(apiQuery("op=pin&id=" + Utils.urlEncode(id)));
    appendToken(url);
    return url.toString();
  }

  /**
   * Pins related to another pin. The title/description let the proxy fall back to a normal search
   * when no Pinterest session is active.
   */
  public static String relatedUrl(String id, String title, String description, String bookmark) {
    StringBuffer url =
        new StringBuffer(
            apiQuery(
                "op=related&n="
                    + pageSize()
                    + "&id="
                    + Utils.urlEncode(id)
                    + "&q="
                    + Utils.urlEncode(relatedQuery(title, description))));
    appendToken(url);
    appendBookmark(url, bookmark);
    return url.toString();
  }

  private static String relatedQuery(String title, String description) {
    String first = title == null ? "" : title.trim();
    String second = description == null ? "" : description.trim();
    if (first.length() == 0) {
      first = second;
      second = "";
    }
    if (second.length() > 160) {
      second = second.substring(0, 160);
    }
    return second.length() == 0 ? first : first + " " + second;
  }

  public static String boardUrl(String username, String slug) {
    StringBuffer url =
        new StringBuffer(
            apiQuery("op=board&u=" + Utils.urlEncode(username) + "&s=" + Utils.urlEncode(slug)));
    appendToken(url);
    return url.toString();
  }

  public static String userPinsUrl(String username, String bookmark) {
    StringBuffer url =
        new StringBuffer(
            apiQuery("op=userpins&n=" + pageSize() + "&u=" + Utils.urlEncode(username)));
    appendToken(url);
    appendBookmark(url, bookmark);
    return url.toString();
  }

  public static String userBoardsUrl(String username, String bookmark) {
    StringBuffer url =
        new StringBuffer(
            apiQuery("op=userboards&n=" + pageSize() + "&u=" + Utils.urlEncode(username)));
    appendToken(url);
    appendBookmark(url, bookmark);
    return url.toString();
  }

  /** True when a Pinterest account is selected on this device. */
  public static boolean hasSession() {
    String token = PinterestAccountsManager.getInstance().getActiveToken();
    return token != null && token.length() > 0;
  }

  /** Boards owned by the logged-in account (used by the save picker and board manager). */
  public static String myBoardsUrl(String bookmark) {
    StringBuffer url =
        new StringBuffer(apiQuery("op=myboards&n=" + pageSize()));
    appendToken(url);
    appendBookmark(url, bookmark);
    return url.toString();
  }

  /** Saves (repins) an existing pin into a real Pinterest board. */
  public static String boardSaveUrl(String boardId, String pinId) {
    StringBuffer url =
        new StringBuffer(
            apiQuery(
                "op=boardsave&board_id="
                    + Utils.urlEncode(boardId)
                    + "&pin_id="
                    + Utils.urlEncode(pinId)));
    appendToken(url);
    return url.toString();
  }

  public static String boardCreateUrl(String name, String description, String privacy) {
    StringBuffer url =
        new StringBuffer(
            apiQuery(
                "op=boardcreate&name="
                    + Utils.urlEncode(name)
                    + "&description="
                    + Utils.urlEncode(description)
                    + "&privacy="
                    + Utils.urlEncode(privacy)));
    appendToken(url);
    return url.toString();
  }

  /** Edits a real board (name/description/privacy). */
  public static String boardEditUrl(String boardId, String name, String description, String privacy) {
    StringBuffer url =
        new StringBuffer(
            apiQuery(
                "op=boardedit&board_id="
                    + Utils.urlEncode(boardId)
                    + "&name="
                    + Utils.urlEncode(name)
                    + "&description="
                    + Utils.urlEncode(description)
                    + "&privacy="
                    + Utils.urlEncode(privacy)));
    appendToken(url);
    return url.toString();
  }

  public static String boardDeleteUrl(String boardId) {
    StringBuffer url =
        new StringBuffer(apiQuery("op=boarddelete&board_id=" + Utils.urlEncode(boardId)));
    appendToken(url);
    return url.toString();
  }

  public static String boardPinsUrl(String username, String slug, String bookmark) {
    return boardPinsUrl(username, slug, "", bookmark);
  }

  public static String boardPinsUrl(
      String username, String slug, String boardId, String bookmark) {
    StringBuffer url =
        new StringBuffer(
            apiQuery(
                "op=boardpins&n="
                    + pageSize()
                    + "&u="
                    + Utils.urlEncode(username)
                    + "&s="
                    + Utils.urlEncode(slug)));
    if (boardId != null && boardId.length() > 0) {
      url.append("&bid=").append(Utils.urlEncode(boardId));
    }
    appendToken(url);
    appendBookmark(url, bookmark);
    return url.toString();
  }

  private static void appendBookmark(StringBuffer url, String bookmark) {
    if (bookmark != null && bookmark.length() > 0) {
      url.append("&bm=").append(Utils.urlEncode(bookmark));
    }
  }

  private static void appendToken(StringBuffer url) {
    String token = PinterestAccountsManager.getInstance().getActiveToken();
    if (token != null && token.length() > 0) {
      url.append("&t=").append(Utils.urlEncode(token));
    }
  }

  /** Starts a Pinterest QR login; the response carries the session token "t". */
  public static String qrStartUrl() {
    return apiQuery("op=qrstart");
  }

  public static String qrPollUrl(String token) {
    return apiQuery("op=qrpoll&t=" + Utils.urlEncode(token));
  }

  /** PNG of the QR code for a session token, served by the proxy. */
  public static String qrImageUrl(String token) {
    return apiQuery("op=qr&t=" + Utils.urlEncode(token));
  }

  /** Home feed of the account identified by {@code token}, paginated by bookmark. */
  public static String homeUrl(String token, String bookmark) {
    StringBuffer url =
        new StringBuffer(apiQuery("op=home&n=" + pageSize() + "&t=" + Utils.urlEncode(token)));
    appendBookmark(url, bookmark);
    return url.toString();
  }

  public static String logoutUrl(String token) {
    return apiQuery("op=logout&t=" + Utils.urlEncode(token));
  }

  /** Routes an i.pinimg.com URL through the configured image proxy. */
  public static String imageUrl(String source) {
    if (source == null || source.length() == 0) {
      return "";
    }
    String proxy = SettingsManager.getInstance().getPinterestImageProxy();
    if (proxy == null || proxy.length() == 0) {
      proxy = Configuration.DEFAULT_PINTEREST_IMAGE_PROXY;
    }
    return proxy + Utils.urlEncode(source);
  }

  public static String pinWebUrl(String id) {
    return "https://www.pinterest.com/pin/" + id + "/";
  }

  public static String commentsUrl(String pinId, String aggregatedId, String bookmark) {
    StringBuffer url = new StringBuffer(apiQuery("op=comments&n=" + pageSize() + "&id=" + Utils.urlEncode(pinId)));
    if (aggregatedId != null && aggregatedId.length() > 0) url.append("&apd=").append(Utils.urlEncode(aggregatedId));
    appendToken(url);
    appendBookmark(url, bookmark);
    return url.toString();
  }

  public static String commentCreateUrl(String pinId, String aggregatedId, String text) {
    StringBuffer url = new StringBuffer(apiQuery("op=comment&id=" + Utils.urlEncode(pinId)
        + "&text=" + Utils.urlEncode(text)));
    if (aggregatedId != null && aggregatedId.length() > 0) url.append("&apd=").append(Utils.urlEncode(aggregatedId));
    appendToken(url);
    return url.toString();
  }

  public static String commentLikeUrl(String pinId, String commentId, boolean like) {
    String op = like ? "commentlike" : "commentunlike";
    StringBuffer url = new StringBuffer(apiQuery("op=" + op + "&id=" + Utils.urlEncode(pinId)
        + "&comment_id=" + Utils.urlEncode(commentId)));
    appendToken(url);
    return url.toString();
  }

  public static String pinLikeUrl(String pinId, boolean like) {
    String op = like ? "pinlike" : "pinunlike";
    StringBuffer url = new StringBuffer(apiQuery("op=" + op + "&id=" + Utils.urlEncode(pinId)));
    appendToken(url);
    return url.toString();
  }

  /** Comment row indexes. */
  public static final int COMMENT_ID = 0;
  public static final int COMMENT_TEXT = 1;
  public static final int COMMENT_USER = 2;
  public static final int COMMENT_NAME = 3;
  public static final int COMMENT_IMAGE = 4;
  public static final int COMMENT_CREATED = 5;
  public static final int COMMENT_LIKES = 6;
  public static final int COMMENT_LIKED = 7;
  public static final int COMMENT_SIZE = 8;

  public static Vector parseComments(String json) {
    Vector result = new Vector();
    try {
      JSONArray items = JSON.getObject(json).getArray("it");
      if (items == null) return result;
      for (int i = 0; i < items.size(); i++) {
        JSONObject item = items.getObject(i);
        if (item == null) continue;
        String[] row = new String[COMMENT_SIZE];
        row[COMMENT_ID] = item.getString("id", "");
        row[COMMENT_TEXT] = item.getString("tx", "");
        row[COMMENT_USER] = item.getString("us", "");
        row[COMMENT_NAME] = item.getString("un", "");
        row[COMMENT_IMAGE] = item.getString("im", "");
        row[COMMENT_CREATED] = item.getString("ct", "");
        row[COMMENT_LIKES] = integerString(item, "lc");
        row[COMMENT_LIKED] = item.getInt("lk", 0) == 1 ? "1" : "0";
        result.addElement(row);
      }
    } catch (Exception e) {}
    return result;
  }

  public static String commentLabel(String[] c) {
    String name = c[COMMENT_NAME];
    if (name == null || name.length() == 0) name = c[COMMENT_USER];
    if (name == null || name.length() == 0) name = Lang.tr("pinterest.comment");
    String text = c[COMMENT_TEXT];
    if (text == null) text = "";
    String likes = c[COMMENT_LIKES];
    String suffix = (likes != null && likes.length() > 0 && !"0".equals(likes)) ? " (" + likes + ")" : "";
    return name + ": " + text + suffix;
  }

  /**
   * Best shareable link for a pin: the public page when the id is numeric, otherwise the direct
   * image URL (search results use internal ids that have no public Pinterest page).
   */
  public static String pinShareUrl(String[] pin) {
    String id = pin[PIN_ID];
    if (isNumeric(id)) {
      return pinWebUrl(id);
    }
    String image = pin[PIN_IMAGE_LARGE];
    if (image == null || image.length() == 0) {
      image = pin[PIN_IMAGE];
    }
    return image == null ? "" : image;
  }

  private static boolean isNumeric(String value) {
    if (value == null || value.length() == 0) {
      return false;
    }
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c < '0' || c > '9') {
        return false;
      }
    }
    return true;
  }

  public static String boardWebUrl(String username, String slug) {
    return "https://www.pinterest.com/" + username + "/" + slug + "/";
  }

  public static String userWebUrl(String username) {
    return "https://www.pinterest.com/" + username + "/";
  }

  public static Vector parsePins(String json) {
    Vector result = new Vector();
    try {
      JSONArray items = JSON.getObject(json).getArray("it");
      if (items == null) {
        return result;
      }
      for (int i = 0; i < items.size(); i++) {
        JSONObject item = items.getObject(i);
        if (item == null) {
          continue;
        }
        String[] row = new String[PIN_SIZE];
        row[PIN_ID] = item.getString("id", "");
        row[PIN_TITLE] = item.getString("ti", "");
        row[PIN_DESCRIPTION] = item.getString("de", "");
        row[PIN_IMAGE] = item.getString("im", "");
        row[PIN_IMAGE_LARGE] = item.getString("im4", "");
        row[PIN_USER_NAME] = item.getString("un", "");
        row[PIN_USER] = item.getString("us", "");
        row[PIN_BOARD_NAME] = item.getString("bd", "");
        row[PIN_BOARD_USER] = item.getString("bus", "");
        row[PIN_BOARD_SLUG] = item.getString("bs", "");
        row[PIN_CREATED] = item.getString("ct", "");
        row[PIN_COMMENT_COUNT] = integerString(item, "cc");
        row[PIN_REACTION_COUNT] = integerString(item, "rc");
        row[PIN_AGGREGATED_ID] = item.getString("apd", "");
        int lk = item.getInt("lk", -1);
        row[PIN_LIKED] = lk == 1 ? "1" : (lk == 0 ? "0" : "");
        result.addElement(row);
      }
    } catch (Exception e) {
    }
    return result;
  }

  public static Vector parseBoards(String json) {
    Vector result = new Vector();
    try {
      JSONArray items = JSON.getObject(json).getArray("it");
      if (items == null) {
        return result;
      }
      for (int i = 0; i < items.size(); i++) {
        JSONObject item = items.getObject(i);
        if (item == null) {
          continue;
        }
        String[] row = new String[BOARD_SIZE];
        row[BOARD_ID] = item.getString("id", "");
        row[BOARD_NAME] = item.getString("n", "");
        row[BOARD_DESCRIPTION] = item.getString("d", "");
        row[BOARD_COVER] = item.getString("c", "");
        row[BOARD_USER] = item.getString("us", "");
        row[BOARD_SLUG] = item.getString("sl", "");
        row[BOARD_PIN_COUNT] = integerString(item, "pc");
        row[BOARD_FOLLOWER_COUNT] = integerString(item, "fc");
        result.addElement(row);
      }
    } catch (Exception e) {
    }
    return result;
  }

  /** Returns the compact board row from an {@code op=board} response, or null. */
  public static String[] parseBoard(String json) {
    try {
      JSONObject item = JSON.getObject(json).getObject("b");
      if (item == null) {
        return null;
      }
      String[] row = new String[BOARD_SIZE];
      row[BOARD_ID] = item.getString("id", "");
      row[BOARD_NAME] = item.getString("n", "");
      row[BOARD_DESCRIPTION] = item.getString("d", "");
      row[BOARD_COVER] = item.getString("c", "");
      row[BOARD_USER] = item.getString("us", "");
      row[BOARD_SLUG] = item.getString("sl", "");
      row[BOARD_PIN_COUNT] = integerString(item, "pc");
      row[BOARD_FOLLOWER_COUNT] = integerString(item, "fc");
      if (row[BOARD_ID].length() == 0) {
        return null;
      }
      return row;
    } catch (Exception e) {
      return null;
    }
  }

  /** Returns the compact user row, or null when the response has no valid user. */
  public static String[] parseUser(String json) {
    try {
      JSONObject user = JSON.getObject(json).getObject("u");
      if (user == null) {
        return null;
      }
      String username = user.getString("us", "");
      if (username.length() == 0) {
        return null;
      }
      String[] row = new String[USER_SIZE];
      row[USER_USERNAME] = username;
      row[USER_NAME] = user.getString("un", "");
      row[USER_ABOUT] = user.getString("ab", "");
      row[USER_IMAGE] = user.getString("im", "");
      row[USER_FOLLOWERS] = integerString(user, "fc");
      row[USER_PIN_COUNT] = integerString(user, "pc");
      row[USER_BOARD_COUNT] = integerString(user, "bc");
      return row;
    } catch (Exception e) {
      return null;
    }
  }

  /** Bookmark for the next page, or an empty string when there are no more items. */
  public static String parseBookmark(String json) {
    try {
      String next = JSON.getObject(json).getString("nx", "");
      return next == null ? "" : next;
    } catch (Exception e) {
      return "";
    }
  }

  /** Session token returned by qrstart/login/qrpoll, or "" when absent. */
  public static String parseSessionToken(String json) {
    try {
      String token = JSON.getObject(json).getString("t", "");
      return token == null ? "" : token;
    } catch (Exception e) {
      return "";
    }
  }

  /** Logged-in username, or "" for a guest or error response. */
  public static String parseAccount(String json) {
    try {
      JSONObject user = JSON.getObject(json).getObject("u");
      if (user == null) {
        return "";
      }
      String username = user.getString("us", "");
      if (username == null || username.length() == 0 || "guest".equals(username)) {
        return "";
      }
      return username;
    } catch (Exception e) {
      return "";
    }
  }

  /** Status of a QR login poll: unscanned, scanned, authenticated, or "" when unknown. */
  public static String parseQrStatus(String json) {
    try {
      JSONObject qr = JSON.getObject(json).getObject("qr");
      if (qr == null) {
        return "";
      }
      String status = qr.getString("status", "");
      return status == null ? "" : status;
    } catch (Exception e) {
      return "";
    }
  }

  /** Error message returned by the proxy, or an empty string when the response is valid. */
  public static String parseError(String json) {
    try {
      JSONObject root = JSON.getObject(json);
      if (root.getInt("ok", 0) != 0) {
        return "";
      }
      String error = root.getString("e", "");
      return error == null ? "" : error;
    } catch (Exception e) {
      return "";
    }
  }

  public static int countItems(String json) {
    try {
      JSONArray items = JSON.getObject(json).getArray("it");
      return items == null ? 0 : items.size();
    } catch (Exception e) {
      return 0;
    }
  }

  /** Strips a leading @ from a typed username and removes surrounding whitespace. */
  public static String cleanUsername(String username) {
    String value = username == null ? "" : username.trim();
    if (value.startsWith("@")) {
      value = value.substring(1).trim();
    }
    return value;
  }

  public static String pinLabel(String[] pin) {
    String title = pin[PIN_TITLE];
    if (title == null || title.length() == 0) {
      title = Lang.tr("pinterest.pin");
    }
    StringBuffer label = new StringBuffer(title);
    String user = pin[PIN_USER_NAME];
    if (user == null || user.length() == 0) {
      user = pin[PIN_USER];
    }
    if (user != null && user.length() > 0) {
      label.append(" - ").append(user);
    }
    String board = pin[PIN_BOARD_NAME];
    if (board != null && board.length() > 0) {
      label.append(" [").append(board).append(']');
    }
    return label.toString();
  }

  public static String boardLabel(String[] board) {
    String name = board[BOARD_NAME];
    if (name == null || name.length() == 0) {
      name = Lang.tr("pinterest.board");
    }
    StringBuffer label = new StringBuffer(name);
    String user = board[BOARD_USER];
    if (user != null && user.length() > 0) {
      label.append(" - @").append(user);
    }
    String count = board[BOARD_PIN_COUNT];
    if (count != null && count.length() > 0 && !"0".equals(count)) {
      label.append(" (").append(count).append(' ').append(Lang.tr("pinterest.pins_short")).append(')');
    }
    return label.toString();
  }

  public static String pinDetails(String[] pin) {
    StringBuffer sb = new StringBuffer();
    appendLine(sb, Lang.tr("pinterest.title_label"), pin[PIN_TITLE]);
    appendLine(sb, Lang.tr("pinterest.author"), userLabel(pin[PIN_USER_NAME], pin[PIN_USER]));
    String board = pin[PIN_BOARD_NAME];
    if (board != null && board.length() > 0) {
      appendLine(sb, Lang.tr("pinterest.board"), board);
    }
    appendLine(sb, Lang.tr("pinterest.reactions"), pin[PIN_REACTION_COUNT]);
    appendLine(sb, Lang.tr("pinterest.comments"), pin[PIN_COMMENT_COUNT]);
    String description = pin[PIN_DESCRIPTION];
    if (description != null && description.length() > 0) {
      sb.append('\n').append(description).append('\n');
    }
    return sb.toString();
  }

  public static String boardDetails(String[] board) {
    StringBuffer sb = new StringBuffer();
    appendLine(sb, Lang.tr("pinterest.board"), board[BOARD_NAME]);
    appendLine(sb, Lang.tr("pinterest.board_owner"), userLabel("", board[BOARD_USER]));
    appendLine(sb, Lang.tr("pinterest.board_pin_count"), board[BOARD_PIN_COUNT]);
    appendLine(sb, Lang.tr("pinterest.board_followers"), board[BOARD_FOLLOWER_COUNT]);
    String description = board[BOARD_DESCRIPTION];
    if (description != null && description.length() > 0) {
      sb.append('\n').append(description).append('\n');
    }
    return sb.toString();
  }

  public static String userDetails(String[] user) {
    StringBuffer sb = new StringBuffer();
    String name = user[USER_NAME];
    if (name == null || name.length() == 0) {
      name = user[USER_USERNAME];
    }
    sb.append(name).append('\n');
    sb.append('@').append(user[USER_USERNAME]).append('\n');
    String about = user[USER_ABOUT];
    if (about == null || about.length() == 0) {
      about = Lang.tr("pinterest.no_description");
    }
    sb.append('\n').append(about).append('\n');
    appendLine(sb, Lang.tr("pinterest.followers"), user[USER_FOLLOWERS]);
    appendLine(sb, Lang.tr("pinterest.pin_count"), user[USER_PIN_COUNT]);
    appendLine(sb, Lang.tr("pinterest.board_count"), user[USER_BOARD_COUNT]);
    return sb.toString();
  }

  private static String userLabel(String name, String username) {
    StringBuffer sb = new StringBuffer();
    if (name != null && name.length() > 0) {
      sb.append(name);
    }
    if (username != null && username.length() > 0) {
      if (sb.length() > 0) {
        sb.append(" (@").append(username).append(')');
      } else {
        sb.append('@').append(username);
      }
    }
    return sb.toString();
  }

  private static void appendLine(StringBuffer sb, String label, String value) {
    if (value == null || value.length() == 0 || "0".equals(value)) {
      return;
    }
    sb.append(label).append(": ").append(value).append('\n');
  }

  private static String integerString(JSONObject obj, String key) {
    try {
      return Integer.toString(obj.getInt(key, 0));
    } catch (Exception e) {
      return "0";
    }
  }
}
