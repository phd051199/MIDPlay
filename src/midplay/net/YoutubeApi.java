package midplay.net;

import cc.nnproject.json.JSON;
import cc.nnproject.json.JSONArray;
import cc.nnproject.json.JSONObject;
import java.util.Vector;
import midplay.store.Configuration;
import midplay.store.SettingsManager;
import midplay.util.HtmlText;
import midplay.util.Utils;

/**
 * URLs and HTML parsing for the S60Tube YouTube front end. S60Tube serves plain XHTML over HTTP,
 * so old MIDP devices can search YouTube without HTTPS and play the extracted audio stream through
 * the normal MIDPlay player.
 */
public final class YoutubeApi {
  /** Compact video row indexes used by the YouTube screens. */
  public static final int VIDEO_ID = 0;
  public static final int VIDEO_TITLE = 1;
  public static final int VIDEO_CHANNEL = 2;
  public static final int VIDEO_CHANNEL_ID = 3;
  public static final int VIDEO_DURATION = 4;
  public static final int VIDEO_META = 5;
  public static final int VIDEO_THUMB = 6;
  public static final int VIDEO_SIZE = 7;

  private static final String BLOCK_MARKER =
      "padding-top:8px;padding-bottom:8px;border-bottom:1px solid #ddd";

  private YoutubeApi() {}

  public static String baseUrl() {
    return Configuration.DEFAULT_YOUTUBE_URL;
  }

  public static String searchUrl(String query) {
    return searchUrl(query, 1);
  }

  /**
   * JSON search endpoint of S60Tube. Unlike the public HTML page, this API accepts the country
   * stored in the YouTube settings, so results follow the selected country.
   */
  public static String searchUrl(String query, int page) {
    StringBuffer url = new StringBuffer(baseUrl());
    url.append("/api/v1/search?q=").append(Utils.urlEncode(query == null ? "" : query));
    String region = SettingsManager.getInstance().getYoutubeRegion();
    if (region != null && region.length() > 0) {
      url.append("&region=").append(region);
    }
    if (page > 1) {
      url.append("&page=").append(page);
    }
    return url.toString();
  }

  /** Public HTML search page, used as a fallback when the JSON endpoint is unavailable. */
  public static String searchHtmlUrl(String query) {
    return baseUrl() + "/search?q=" + Utils.urlEncode(query == null ? "" : query);
  }

  public static String audioUrl(String videoId) {
    return baseUrl() + "/audioplayback?v=" + Utils.urlEncode(videoId == null ? "" : videoId);
  }

  public static String videoPageUrl(String videoId) {
    return baseUrl() + "/video/" + Utils.urlEncode(videoId == null ? "" : videoId);
  }

  public static String watchUrl(String videoId) {
    return "https://www.youtube.com/watch?v=" + (videoId == null ? "" : videoId);
  }

  public static String thumbnailUrl(String videoId) {
    if (videoId == null || videoId.length() == 0) {
      return "";
    }
    return "https://img.youtube.com/vi/" + videoId + "/mqdefault.jpg";
  }

  /** Wraps a YouTube image URL in the OpenTTY proxy so old devices never need HTTPS. */
  public static String imageUrl(String source) {
    if (source == null || source.length() == 0) {
      return "";
    }
    return Configuration.DEFAULT_YOUTUBE_IMAGE_PROXY + Utils.urlEncode(source);
  }

  /**
   * Parses a search response. The JSON search endpoint and the public HTML page are both accepted
   * so the client keeps working if one of them is unavailable.
   */
  public static Vector parseVideos(String body) {
    if (body == null || body.length() == 0) {
      return new Vector();
    }
    int from = 0;
    while (from < body.length() && isSpace(body.charAt(from))) {
      from++;
    }
    if (from < body.length() && body.charAt(from) == '[') {
      return parseJsonVideos(body);
    }
    return parseHtmlVideos(body);
  }

  /**
   * Parses the video cards of a S60Tube search result page. Each card repeats the same
   * {@code /video/<id>} link three times, so the parser works from the card wrapper and keeps one
   * row per video.
   */
  private static Vector parseHtmlVideos(String html) {
    Vector result = new Vector();
    if (html == null || html.length() == 0) {
      return result;
    }
    int from = 0;
    while (true) {
      int start = html.indexOf(BLOCK_MARKER, from);
      if (start < 0) {
        break;
      }
      int next = html.indexOf(BLOCK_MARKER, start + BLOCK_MARKER.length());
      int end = next < 0 ? html.length() : next;
      String block = html.substring(start, end);
      from = end;

      int link = block.indexOf("href=\"/video/");
      if (link < 0) {
        continue;
      }
      int idStart = link + "href=\"/video/".length();
      int idEnd = block.indexOf('"', idStart);
      if (idEnd <= idStart) {
        continue;
      }
      String id = block.substring(idStart, idEnd);
      if (!isVideoId(id)) {
        continue;
      }

      String title = extractTitle(block, id);
      if (title.length() == 0) {
        title = id;
      }
      String channel = "";
      String channelId = "";
      int channelLink = block.indexOf("href=\"/channel/");
      if (channelLink >= 0) {
        int channelStart = channelLink + "href=\"/channel/".length();
        int channelEnd = block.indexOf('"', channelStart);
        if (channelEnd > channelStart) {
          channelId = block.substring(channelStart, channelEnd);
        }
        channel = anchorText(block, channelLink);
      }

      String[] row = new String[VIDEO_SIZE];
      row[VIDEO_ID] = id;
      row[VIDEO_TITLE] = title;
      row[VIDEO_CHANNEL] = channel;
      row[VIDEO_CHANNEL_ID] = channelId;
      row[VIDEO_DURATION] = findDuration(block);
      row[VIDEO_META] = findMeta(block);
      row[VIDEO_THUMB] = thumbnailUrl(id);
      result.addElement(row);
    }
    return result;
  }

  private static boolean isSpace(char c) {
    return c == ' ' || c == '\n' || c == '\r' || c == '\t';
  }

  private static Vector parseJsonVideos(String json) {    Vector result = new Vector();
    try {
      JSONArray items = JSON.getArray(json);
      if (items == null) {
        return result;
      }
      for (int i = 0; i < items.size(); i++) {
        JSONObject item = items.getObject(i);
        if (item == null || !"video".equals(item.getString("type", ""))) {
          continue;
        }
        String id = item.getString("videoId", "");
        if (!isVideoId(id)) {
          continue;
        }
        String title = item.getString("title", "");
        if (title.length() == 0) {
          title = id;
        }
        String[] row = new String[VIDEO_SIZE];
        row[VIDEO_ID] = id;
        row[VIDEO_TITLE] = title.trim();
        row[VIDEO_CHANNEL] = item.getString("author", "").trim();
        row[VIDEO_CHANNEL_ID] = item.getString("authorId", "");
        row[VIDEO_DURATION] = jsonDuration(item);
        row[VIDEO_META] = jsonMeta(item);
        row[VIDEO_THUMB] = thumbnailUrl(id);
        result.addElement(row);
      }
    } catch (Exception e) {
      // Malformed JSON is treated as an empty result so the caller can fall back to HTML.
    }
    return result;
  }

  private static String jsonDuration(JSONObject item) {
    try {
      JSONArray overlays = item.getArray("thumbnailOverlays");
      if (overlays != null) {
        for (int i = 0; i < overlays.size(); i++) {
          JSONObject overlay = overlays.getObject(i);
          if (overlay != null
              && "ThumbnailOverlayTimeStatus".equals(overlay.getString("type", ""))) {
            String text = overlay.getString("text", "").trim();
            if (isClock(text)) {
              return text;
            }
          }
        }
      }
    } catch (Exception e) {
    }
    return "";
  }

  private static String jsonMeta(JSONObject item) {
    StringBuffer meta = new StringBuffer();
    String views = item.getString("viewCountText", "").trim();
    String published = item.getString("publishedText", "").trim();
    if (views.length() > 0) {
      meta.append(views);
    }
    if (published.length() > 0) {
      if (meta.length() > 0) {
        meta.append(" • ");
      }
      meta.append(published);
    }
    return meta.toString();
  }

  /** Returns the next-page URL from a S60Tube result page, or an empty string on the last page. */
  public static String parseNextPageUrl(String html) {
    if (html == null) {
      return "";
    }
    int marker = html.indexOf("action=next");
    if (marker < 0) {
      return "";
    }
    int href = lastIndexOf(html, "href=\"", marker);
    if (href < 0) {
      return "";
    }
    int start = href + "href=\"".length();
    int end = html.indexOf('"', start);
    if (end <= start) {
      return "";
    }
    String value = decode(html.substring(start, end));
    if (value.startsWith("http://") || value.startsWith("https://")) {
      return value;
    }
    if (value.startsWith("/")) {
      return baseUrl() + value;
    }
    return baseUrl() + "/" + value;
  }

  public static String videoLabel(String[] video) {
    if (video == null) {
      return "";
    }
    String title = value(video, VIDEO_TITLE);
    String channel = value(video, VIDEO_CHANNEL);
    String duration = value(video, VIDEO_DURATION);
    StringBuffer label = new StringBuffer(title);
    if (channel.length() > 0) {
      label.append('\n').append(channel);
    }
    if (duration.length() > 0) {
      if (channel.length() > 0) {
        label.append(" • ");
      } else {
        label.append('\n');
      }
      label.append(duration);
    }
    return label.toString();
  }

  public static String videoDetails(String[] video) {
    StringBuffer text = new StringBuffer();
    text.append(value(video, VIDEO_TITLE));
    appendLine(text, "youtube.channel", value(video, VIDEO_CHANNEL));
    appendLine(text, "youtube.duration", value(video, VIDEO_DURATION));
    appendLine(text, "youtube.stats", value(video, VIDEO_META));
    appendLine(text, "youtube.link", watchUrl(value(video, VIDEO_ID)));
    return text.toString();
  }

  /** Rebuilds a row from a saved favorite document (used by {@code YoutubeFavoritesManager}). */
  public static String[] createVideo(
      String id, String title, String channel, String channelId, String duration, String meta) {
    String[] row = new String[VIDEO_SIZE];
    row[VIDEO_ID] = id == null ? "" : id;
    row[VIDEO_TITLE] = title == null ? "" : title;
    row[VIDEO_CHANNEL] = channel == null ? "" : channel;
    row[VIDEO_CHANNEL_ID] = channelId == null ? "" : channelId;
    row[VIDEO_DURATION] = duration == null ? "" : duration;
    row[VIDEO_META] = meta == null ? "" : meta;
    row[VIDEO_THUMB] = thumbnailUrl(row[VIDEO_ID]);
    return row;
  }

  public static int parseDurationSeconds(String label) {
    if (label == null || label.length() == 0) {
      return 0;
    }
    int total = 0;
    int part = 0;
    boolean found = false;
    for (int i = 0; i < label.length(); i++) {
      char c = label.charAt(i);
      if (c >= '0' && c <= '9') {
        part = part * 10 + (c - '0');
        found = true;
      } else if (c == ':') {
        total = (total + part) * 60;
        part = 0;
      } else if (found) {
        break;
      }
    }
    if (!found) {
      return 0;
    }
    return total + part;
  }

  public static boolean isYoutube(String url) {
    String host = host(url);
    return host != null
        && (host.equals("youtube.com")
            || host.endsWith(".youtube.com")
            || host.equals("youtu.be")
            || host.equals("youtube-nocookie.com")
            || host.endsWith(".youtube-nocookie.com"));
  }

  public static String extractVideoId(String url) {
    if (url == null) {
      return null;
    }
    String host = host(url);
    if (host == null) {
      return null;
    }
    String path = path(url);
    String[] parts = segments(path);
    if (host.equals("youtu.be")) {
      return parts.length > 0 && isVideoId(parts[0]) ? parts[0] : null;
    }
    String id = queryParam(url, "v");
    if (isVideoId(id)) {
      return id;
    }
    if (parts.length >= 2) {
      String first = parts[0].toLowerCase();
      if ((first.equals("shorts")
              || first.equals("embed")
              || first.equals("live")
              || first.equals("v")
              || first.equals("e"))
          && isVideoId(parts[1])) {
        return parts[1];
      }
    }
    return null;
  }

  /** Search terms carried by a YouTube results URL, or an empty string for other links. */
  public static String extractSearchQuery(String url) {
    String path = path(url);
    if (path == null || !path.toLowerCase().startsWith("/results")) {
      return "";
    }
    String query = queryParam(url, "search_query");
    if (query.length() == 0) {
      query = queryParam(url, "q");
    }
    return query;
  }

  private static int lastIndexOf(String text, String needle, int from) {
    int limit = Math.min(from, text.length() - needle.length());
    for (int i = limit; i >= 0; i--) {
      if (text.regionMatches(false, i, needle, 0, needle.length())) {
        return i;
      }
    }
    return -1;
  }

  private static String extractTitle(String block, String id) {
    String marker = "href=\"/video/" + id + "\" style=\"text-decoration:none;display:block";
    int link = block.indexOf(marker);
    if (link >= 0) {
      String title = anchorText(block, link);
      if (title.length() > 0) {
        return title;
      }
    }
    int from = 0;
    while (true) {
      int start = block.indexOf("href=\"/video/" + id + "\"", from);
      if (start < 0) {
        return "";
      }
      String text = anchorText(block, start);
      if (text.length() > 0
          && !text.equalsIgnoreCase("Video")
          && !text.equalsIgnoreCase("Audio")) {
        return text;
      }
      from = start + 1;
    }
  }

  private static String anchorText(String block, int linkStart) {
    int tagEnd = block.indexOf('>', linkStart);
    if (tagEnd < 0) {
      return "";
    }
    int end = block.indexOf("</a>", tagEnd + 1);
    if (end < 0) {
      return "";
    }
    return HtmlText.toText(block.substring(tagEnd + 1, end)).trim();
  }

  private static String findDuration(String block) {
    int from = 0;
    while (true) {
      int start = block.indexOf("<span", from);
      if (start < 0) {
        return "";
      }
      int tagEnd = block.indexOf('>', start);
      int end = tagEnd < 0 ? -1 : block.indexOf("</span>", tagEnd + 1);
      if (tagEnd >= 0 && end > tagEnd) {
        String text = HtmlText.toText(block.substring(tagEnd + 1, end)).trim();
        if (isClock(text)) {
          return text;
        }
      }
      from = start + 1;
    }
  }

  private static boolean isClock(String text) {
    if (text == null || text.length() < 4 || text.length() > 8) {
      return false;
    }
    int colons = 0;
    int digits = 0;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == ':') {
        colons++;
      } else if (c >= '0' && c <= '9') {
        digits++;
      } else {
        return false;
      }
    }
    return colons > 0 && digits >= 3;
  }

  private static String findMeta(String block) {
    String marker = "color:#666;padding-bottom:2px\">";
    int start = block.indexOf(marker);
    if (start >= 0) {
      int textStart = start + marker.length();
      int end = block.indexOf("</div>", textStart);
      if (end > textStart) {
        return HtmlText.toText(block.substring(textStart, end)).trim();
      }
    }
    int views = block.indexOf(" views");
    if (views >= 0) {
      int startTag = block.lastIndexOf('>', views);
      int endTag = block.indexOf('<', views);
      if (startTag >= 0 && endTag > startTag) {
        return HtmlText.toText(block.substring(startTag + 1, endTag)).trim();
      }
    }
    return "";
  }

  private static void appendLine(StringBuffer text, String labelKey, String value) {
    if (value == null || value.length() == 0) {
      return;
    }
    if (text.length() > 0) {
      text.append('\n');
    }
    text.append(midplay.util.Lang.tr(labelKey)).append(": ").append(value);
  }

  private static String value(String[] row, int index) {
    if (row == null || index < 0 || index >= row.length || row[index] == null) {
      return "";
    }
    return row[index];
  }

  public static boolean isVideoId(String id) {
    if (id == null || id.length() < 6 || id.length() > 20) {
      return false;
    }
    for (int i = 0; i < id.length(); i++) {
      char c = id.charAt(i);
      if (!((c >= 'a' && c <= 'z')
          || (c >= 'A' && c <= 'Z')
          || (c >= '0' && c <= '9')
          || c == '-'
          || c == '_')) {
        return false;
      }
    }
    return true;
  }

  private static String host(String url) {
    if (url == null) {
      return null;
    }
    String value = url.trim();
    if (value.length() == 0) {
      return null;
    }
    int scheme = value.indexOf("://");
    if (scheme >= 0) {
      String protocol = value.substring(0, scheme).toLowerCase();
      if (!protocol.equals("http") && !protocol.equals("https")) {
        return null;
      }
      value = value.substring(scheme + 3);
    }
    int slash = value.indexOf('/');
    String host = slash < 0 ? value : value.substring(0, slash);
    int at = host.lastIndexOf('@');
    if (at >= 0) {
      host = host.substring(at + 1);
    }
    int colon = host.indexOf(':');
    if (colon >= 0) {
      host = host.substring(0, colon);
    }
    host = host.toLowerCase();
    if (host.startsWith("www.")) {
      host = host.substring(4);
    }
    return host.length() == 0 ? null : host;
  }

  private static String path(String url) {
    if (url == null) {
      return null;
    }
    String value = url.trim();
    int scheme = value.indexOf("://");
    if (scheme >= 0) {
      value = value.substring(scheme + 3);
    }
    int slash = value.indexOf('/');
    if (slash < 0) {
      return "/";
    }
    String path = value.substring(slash);
    int cut = path.indexOf('?');
    if (cut >= 0) {
      path = path.substring(0, cut);
    }
    cut = path.indexOf('#');
    if (cut >= 0) {
      path = path.substring(0, cut);
    }
    return path;
  }

  private static String[] segments(String path) {
    Vector parts = new Vector();
    if (path != null) {
      int start = 0;
      for (int i = 0; i <= path.length(); i++) {
        if (i == path.length() || path.charAt(i) == '/') {
          String part = path.substring(start, i);
          if (part.length() > 0) {
            parts.addElement(part);
          }
          start = i + 1;
        }
      }
    }
    String[] result = new String[parts.size()];
    for (int i = 0; i < result.length; i++) {
      result[i] = (String) parts.elementAt(i);
    }
    return result;
  }

  private static String queryParam(String url, String name) {
    if (url == null || name == null) {
      return "";
    }
    int question = url.indexOf('?');
    if (question < 0) {
      return "";
    }
    int from = question + 1;
    while (from < url.length()) {
      int end = url.indexOf('&', from);
      if (end < 0) {
        end = url.length();
      }
      int eq = url.indexOf('=', from);
      if (eq >= 0 && eq < end && url.substring(from, eq).equals(name)) {
        return decodePercent(url.substring(eq + 1, end));
      }
      from = end + 1;
    }
    return "";
  }

  private static String decode(String value) {
    return HtmlText.toText(value).trim();
  }

  private static String decodePercent(String value) {
    if (value == null || value.indexOf('%') < 0 && value.indexOf('+') < 0) {
      return value == null ? "" : value;
    }
    StringBuffer out = new StringBuffer(value.length());
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c == '+') {
        out.append(' ');
      } else if (c == '%' && i + 2 < value.length()) {
        int hi = hex(value.charAt(i + 1));
        int lo = hex(value.charAt(i + 2));
        if (hi >= 0 && lo >= 0) {
          out.append((char) ((hi << 4) + lo));
          i += 2;
        } else {
          out.append(c);
        }
      } else {
        out.append(c);
      }
    }
    return out.toString();
  }

  private static int hex(char c) {
    if (c >= '0' && c <= '9') {
      return c - '0';
    }
    if (c >= 'a' && c <= 'f') {
      return c - 'a' + 10;
    }
    if (c >= 'A' && c <= 'F') {
      return c - 'A' + 10;
    }
    return -1;
  }
}
