package midplay.net;

import cc.nnproject.json.JSON;
import cc.nnproject.json.JSONArray;
import cc.nnproject.json.JSONObject;
import java.util.Vector;
import midplay.store.SettingsManager;
import midplay.util.HtmlText;
import midplay.util.Lang;
import midplay.util.Utils;

/**
 * URLs and JSON parsing for the Wattpad v3 endpoints. Wattpad has no documented public API (v4 is
 * gone), so this relies on the internal v3 endpoints that the web reader itself uses; the parsing is
 * defensive because the shape may change without notice.
 */
public final class WattpadApi {
  /** Indexes into the story rows returned by {@link #parseStories}. */
  public static final int STORY_ID = 0;

  public static final int STORY_TITLE = 1;
  public static final int STORY_AUTHOR = 2;
  public static final int STORY_PARTS = 3;
  public static final int STORY_MATURE = 4;
  public static final int STORY_COVER = 5;
  public static final int STORY_SIZE = 6;

  /** Indexes into the chapter rows returned by {@link #parseParts}. */
  public static final int PART_ID = 0;
  public static final int PART_TITLE = 1;
  public static final int PART_SIZE = 2;

  /** Indexes into the user rows returned by {@link #parseUsers}. */
  public static final int USER_NAME = 0;
  public static final int USER_DISPLAY = 1;
  public static final int USER_SIZE = 2;

  /** Indexes into the comment rows returned by {@link #parseComments}. */
  public static final int COMMENT_ID = 0;
  public static final int COMMENT_AUTHOR = 1;
  public static final int COMMENT_BODY = 2;
  public static final int COMMENT_CREATED = 3;
  public static final int COMMENT_LIKES = 4;
  public static final int COMMENT_REPLIES = 5;
  public static final int COMMENT_SIZE = 6;

  /** Resource namespaces used by the comments API. */
  public static final String COMMENTS_PARTS = "parts";
  public static final String COMMENTS_REPLIES = "comments";

  private static final int COMMENTS_LIMIT = 20;

  /** Everything the story screen needs, produced from a single JSON parse. */
  public static final class StoryData {
    public boolean valid;
    public String title = "";
    public Vector parts = new Vector();
    public String description = "";
    public String details = "";
    public String author = "";
    public String cover = "";
    public String error = "";

    /** Message to show when {@link #parts} is empty: server error, or a parse failure. */
    public String errorMessage() {
      if (error != null && error.length() > 0) {
        return error;
      }
      return valid ? "" : Lang.tr("wattpad.parse_error");
    }
  }

  private static final String SEARCH_FIELDS =
      "&fields=stories(id,title,numParts,mature,cover,user(name))";
  private static final int SEARCH_LIMIT = 20;

  /**
   * Wattpad language ids (1..57, 51 unused). The names are the native labels the site itself shows,
   * so no translation is needed; ids 47 and 52 repeat a name and are dropped from the picker.
   */
  private static final String[] LANGUAGE_NAMES = {
    null,
    "English",
    "Français",
    "Italiano",
    "Deutsch",
    "Español",
    "Português",
    "Русский",
    "繁體中文",
    "日本語",
    "한국어",
    "Other",
    "简体中文",
    "Nederlands",
    "Polski",
    "Română",
    "العربية",
    "עברית",
    "Filipino",
    "Tiếng Việt",
    "Bahasa Indonesia",
    "हिन्दी",
    "Bahasa Melayu",
    "Türkçe",
    "Česky",
    "മലയാളം",
    "Svenska",
    "Norsk",
    "Magyar",
    "Dansk",
    "ελληνικά",
    "فارسی",
    "ภาษาไทย",
    "Íslenska",
    "Suomi",
    "Eesti",
    "Latviešu",
    "Lietuvių",
    "Català",
    "Босански",
    "Српски",
    "Hrvatski",
    "Slovenščina",
    "Български",
    "Slovenčina",
    "Беларускі",
    "Українська",
    "हिन्दी",
    "اُردُو",
    "தமிழ்",
    "Kiswahili",
    null,
    "Português",
    "ગુજરાતી",
    "ଓଡ଼ିଆ",
    "ਪੰਜਾਬੀ",
    "অসমীয়া",
    "मराठी"
  };

  private static int[] languageIds;

  private WattpadApi() {}

  /** Native name of a Wattpad language id, or null when the id is unknown. */
  public static String getLanguageName(int id) {
    if (id <= 0 || id >= LANGUAGE_NAMES.length) {
      return null;
    }
    return LANGUAGE_NAMES[id];
  }

  /** Language ids offered in the search filter: no gaps and no repeated names, in id order. */
  public static int[] getLanguageIds() {
    if (languageIds == null) {
      Vector ids = new Vector();
      for (int i = 1; i < LANGUAGE_NAMES.length; i++) {
        String name = LANGUAGE_NAMES[i];
        if (name == null) {
          continue;
        }
        boolean duplicate = false;
        for (int k = 0; k < ids.size(); k++) {
          int known = ((Integer) ids.elementAt(k)).intValue();
          if (name.equals(LANGUAGE_NAMES[known])) {
            duplicate = true;
            break;
          }
        }
        if (!duplicate) {
          ids.addElement(new Integer(i));
        }
      }
      int[] result = new int[ids.size()];
      for (int i = 0; i < result.length; i++) {
        result[i] = ((Integer) ids.elementAt(i)).intValue();
      }
      languageIds = result;
    }
    return languageIds;
  }

  public static int getSearchLimit() {
    return SEARCH_LIMIT;
  }

  /** Number of story rows in a response, before the mature-content filter is applied. */
  public static int countStories(String json) {
    try {
      JSONArray stories = JSON.getObject(json).getArray("stories");
      return stories == null ? 0 : stories.size();
    } catch (Exception e) {
      return 0;
    }
  }

  /** Number of user rows in a response. */
  public static int countUsers(String json) {
    try {
      JSONArray users = JSON.getArray(json);
      return users == null ? 0 : users.size();
    } catch (Exception e) {
      return 0;
    }
  }

  /** Search endpoint URL, already routed through the configured proxy. */
  public static String searchUrl(String query, int offset, int language) {
    StringBuffer url = new StringBuffer();
    url.append("https://www.wattpad.com/api/v3/stories?query=")
        .append(Utils.urlEncode(query))
        .append("&limit=")
        .append(SEARCH_LIMIT)
        .append("&offset=")
        .append(offset);
    if (getLanguageName(language) != null) {
      url.append("&language=").append(language);
    }
    url.append(SEARCH_FIELDS);
    return route(url.toString());
  }

  /** Story details (description and chapter list) URL, already routed through the proxy. */
  public static String storyUrl(String storyId) {
    return route("https://www.wattpad.com/api/v3/stories/" + storyId);
  }

  /** User search URL, already routed through the proxy. */
  public static String usersUrl(String query, int offset) {
    return route(
        "https://www.wattpad.com/api/v3/users?query="
            + Utils.urlEncode(query)
            + "&limit="
            + SEARCH_LIMIT
            + "&offset="
            + offset
            + "&fields=username,name,avatar");
  }

  /** Stories published by a user, already routed through the proxy. */
  public static String userStoriesUrl(String username, int offset) {
    return route(
        "https://www.wattpad.com/api/v3/users/"
            + Utils.urlEncode(username)
            + "/stories?limit="
            + SEARCH_LIMIT
            + "&offset="
            + offset
            + SEARCH_FIELDS);
  }

  /** Stories of a public reading list, already routed through the proxy. */
  public static String listStoriesUrl(String listId, int offset) {
    return route(
        "https://www.wattpad.com/api/v3/lists/"
            + listId
            + "/stories?limit="
            + SEARCH_LIMIT
            + "&offset="
            + offset
            + SEARCH_FIELDS);
  }

  /** Similar stories (recommendations) for a story, already routed through the proxy. */
  public static String recommendationsUrl(String storyId) {
    return route(
        "https://www.wattpad.com/api/v3/stories/"
            + storyId
            + "/recommendations?limit="
            + SEARCH_LIMIT);
  }

  /** Public profile of one user, already routed through the proxy. */
  public static String userUrl(String username) {
    return route("https://www.wattpad.com/api/v3/users/" + Utils.urlEncode(username));
  }

  /** Metadata of one chapter (used to find out which story it belongs to). */
  public static String partInfoUrl(String partId) {
    return route("https://www.wattpad.com/api/v3/story_parts/" + partId);
  }

  /**
   * Comments of a chapter ({@code parts}) or of another comment ({@code comments}), already routed
   * through the proxy. {@code after} is the cursor returned by {@link #parseCommentsAfter}.
   */
  public static String commentsUrl(String namespace, String resourceId, String after) {
    StringBuffer url = new StringBuffer();
    url.append("https://www.wattpad.com/v5/comments/namespaces/")
        .append(namespace)
        .append("/resources/")
        .append(resourceId)
        .append("/comments?limit=")
        .append(COMMENTS_LIMIT);
    if (after != null && after.length() > 0) {
      // Cursors use "_" where the API expects "#"; urlEncode then makes them %23.
      url.append("&after=").append(Utils.urlEncode(after.replace('_', '#')));
    }
    return route(url.toString());
  }

  /** Metadata of a reading list (its name, among other fields). */
  public static String listInfoUrl(String listId) {
    return route("https://www.wattpad.com/api/v3/lists/" + listId);
  }

  /** One page of a chapter's text, already routed through the proxy. */
  public static String chapterUrl(String partId, int page) {
    return route("https://www.wattpad.com/apiv2/?m=storytext&id=" + partId + "&page=" + page);
  }

  private static String route(String url) {
    return SettingsManager.getInstance().routeHttp(url);
  }

  /**
   * Parses a search response into rows laid out with the {@code STORY_*} indexes. Stories marked as
   * mature are skipped unless {@code includeMature} is set.
   */
  public static Vector parseStories(String json, boolean includeMature) {
    Vector result = new Vector();
    try {
      JSONArray stories = JSON.getObject(json).getArray("stories");
      if (stories == null) {
        return result;
      }
      for (int i = 0; i < stories.size(); i++) {
        JSONObject story = stories.getObject(i);
        if (story == null) {
          continue;
        }
        boolean mature = story.getBoolean("mature", false);
        if (mature && !includeMature) {
          continue;
        }
        String id = story.getString("id", "");
        if (id.length() == 0) {
          continue;
        }
        String[] row = new String[STORY_SIZE];
        row[STORY_ID] = id;
        row[STORY_TITLE] = story.getString("title", Lang.tr("wattpad.title"));
        row[STORY_AUTHOR] = authorOf(story);
        row[STORY_PARTS] = Integer.toString(story.getInt("numParts", 0));
        row[STORY_MATURE] = mature ? "1" : "0";
        row[STORY_COVER] = story.getString("cover", "");
        result.addElement(row);
      }
    } catch (Exception e) {
    }
    return result;
  }

  private static String authorOf(JSONObject story) {
    try {
      JSONObject user = story.getObject("user");
      if (user != null) {
        return user.getString("name", "");
      }
    } catch (Exception e) {
    }
    return "";
  }

  /** Parses the story description; empty when the response cannot be read. */
  public static String parseDescription(String json) {
    try {
      String description = JSON.getObject(json).getString("description", "");
      return description == null ? "" : description.trim();
    } catch (Exception e) {
      return "";
    }
  }

  /** Cover image URL of a story; empty when the response has none. */
  public static String parseCover(String json) {
    try {
      String cover = JSON.getObject(json).getString("cover", "");
      return cover == null ? "" : cover.trim();
    } catch (Exception e) {
      return "";
    }
  }

  /**
   * Error message carried by a Wattpad response, an empty string for a valid response, or a
   * readable message when the body is not JSON at all. This lets screens tell a broken/blocked
   * response apart from a story that genuinely has no chapters.
   */
  public static String parseError(String json) {
    try {
      JSONObject root = JSON.getObject(json);
      if (root == null) {
        return Lang.tr("wattpad.parse_error");
      }
      return errorOf(root);
    } catch (Exception e) {
      return Lang.tr("wattpad.parse_error");
    }
  }

  /**
   * Parses the whole story response once. The story screen used to call six separate parsers, each
   * re-reading the entire JSON, which froze the UI on long stories; this keeps a single pass and can
   * safely run on the network thread.
   */
  public static StoryData parseStory(String json) {
    StoryData data = new StoryData();
    try {
      JSONObject story = JSON.getObject(json);
      if (story == null) {
        return data;
      }
      data.valid = true;
      data.title = text(story, "title");
      data.description = text(story, "description");
      data.cover = text(story, "cover");
      data.parts = parseParts(story);
      data.details = storyDetails(story);
      data.author = authorUsername(story);
      data.error = errorOf(story);
    } catch (Exception e) {
      // valid stays false so the caller can show the parse-error message.
    }
    return data;
  }

  private static String text(JSONObject object, String key) {
    try {
      String value = object.getString(key, "");
      return value == null ? "" : value.trim();
    } catch (Exception e) {
      return "";
    }
  }

  private static String errorOf(JSONObject object) {
    try {
      String error = object.getString("error", "");
      if (error == null || error.length() == 0) {
        error = object.getString("message", "");
      }
      return error == null ? "" : error.trim();
    } catch (Exception e) {
      return "";
    }
  }

  /** Routes a cover image through the shared HTTP image proxy used by the other services. */
  public static String imageUrl(String source) {
    if (source == null || source.length() == 0) {
      return "";
    }
    String proxy = SettingsManager.getInstance().getRedditImageProxy();
    if (proxy == null || proxy.length() == 0) {
      proxy = midplay.store.Configuration.DEFAULT_REDDIT_IMAGE_PROXY;
    }
    return proxy + Utils.urlEncode(source);
  }

  /** Parses the story title; empty when the response cannot be read. */
  public static String parseTitle(String json) {
    try {
      return text(JSON.getObject(json), "title");
    } catch (Exception e) {
      return "";
    }
  }

  /** Username of the author of a story; empty when it cannot be read. */
  public static String parseAuthorUsername(String json) {
    try {
      return authorUsername(JSON.getObject(json));
    } catch (Exception e) {
      return "";
    }
  }

  private static String authorUsername(JSONObject story) {
    try {
      JSONObject user = story.getObject("user");
      if (user != null) {
        String username = user.getString("username", "");
        if (username.length() == 0) {
          username = user.getString("name", "");
        }
        return username;
      }
    } catch (Exception e) {
    }
    return "";
  }

  /** Multi-line overview of a story: author, chapters, reads, votes, status, language and tags. */
  public static String parseStoryDetails(String json) {
    try {
      return storyDetails(JSON.getObject(json));
    } catch (Exception e) {
      return "";
    }
  }

  private static String storyDetails(JSONObject story) {
    StringBuffer sb = new StringBuffer();
    try {
      appendLine(sb, Lang.tr("wattpad.story_title"), story.getString("title", ""));
      JSONObject user = null;
      try {
        user = story.getObject("user");
      } catch (Exception ignored) {
      }
      if (user != null) {
        String name = user.getString("fullname", "");
        if (name.length() == 0) {
          name = user.getString("name", "");
        }
        String username = user.getString("username", "");
        if (username.length() == 0) {
          username = user.getString("name", "");
        }
        String author = name;
        if (username.length() > 0 && !username.equals(name)) {
          author =
              author.length() == 0 ? "@" + username : author + " (@" + username + ")";
        }
        appendLine(sb, Lang.tr("wattpad.story_author"), author);
      }
      appendLine(sb, Lang.tr("wattpad.story_parts"), Integer.toString(story.getInt("numParts", 0)));
      appendLine(sb, Lang.tr("wattpad.story_reads"), Long.toString(story.getLong("readCount", 0)));
      appendLine(sb, Lang.tr("wattpad.story_votes"), Long.toString(story.getLong("voteCount", 0)));
      appendLine(
          sb,
          Lang.tr("wattpad.story_completed"),
          story.getBoolean("completed", false) ? Lang.tr("wattpad.yes") : Lang.tr("wattpad.no"));
      String tags = tagsOf(story);
      if (tags.length() > 0) {
        appendLine(sb, Lang.tr("wattpad.story_tags"), tags);
      }
      String language = languageNameOf(story);
      if (language != null) {
        appendLine(sb, Lang.tr("wattpad.story_language"), language);
      }
      String description = story.getString("description", "");
      if (description != null && description.trim().length() > 0) {
        sb.append('\n').append(description.trim());
      }
    } catch (Exception e) {
    }
    return sb.toString();
  }

  /** Language name from either an id or an embedded {"id":..,"name":..} object. */
  private static String languageNameOf(JSONObject obj) {
    try {
      JSONObject language = obj.getObject("language");
      if (language != null) {
        String indexed = getLanguageName(language.getInt("id", 0));
        if (indexed != null) {
          return indexed;
        }
        String named = language.getString("name", "");
        if (named.length() > 0) {
          return named;
        }
      }
    } catch (Exception ignored) {
    }
    try {
      return getLanguageName(obj.getInt("language", 0));
    } catch (Exception e) {
      return null;
    }
  }

  private static String tagsOf(JSONObject story) {    StringBuffer sb = new StringBuffer();
    try {
      JSONArray tags = story.getArray("tags");
      if (tags != null) {
        for (int i = 0; i < tags.size(); i++) {
          String tag = tags.getString(i);
          if (tag == null || tag.length() == 0) {
            continue;
          }
          if (sb.length() > 0) {
            sb.append(", ");
          }
          sb.append(tag);
        }
      }
    } catch (Exception e) {
    }
    return sb.toString();
  }

  private static void appendLine(StringBuffer sb, String label, String value) {
    if (value == null || value.length() == 0) {
      return;
    }
    sb.append(label).append(": ").append(value).append('\n');
  }

  /** Parses the reading list name; empty when the response cannot be read. */
  public static String parseListName(String json) {
    try {
      String name = JSON.getObject(json).getString("name", "");
      return name == null ? "" : name.trim();
    } catch (Exception e) {
      return "";
    }
  }

  /** Story id that owns a chapter, read from a {@code story_parts} response. */
  public static String parsePartStoryId(String json) {
    try {
      String id = JSON.getObject(json).getString("groupId", "");
      return id == null ? "" : id.trim();
    } catch (Exception e) {
      return "";
    }
  }

  /** Parses a user search response into rows laid out with the {@code USER_*} indexes. */
  public static Vector parseUsers(String json) {
    Vector result = new Vector();
    try {
      JSONArray users = JSON.getArray(json);
      for (int i = 0; i < users.size(); i++) {
        JSONObject user = users.getObject(i);
        if (user == null) {
          continue;
        }
        String username = user.getString("username", "");
        if (username.length() == 0) {
          continue;
        }
        String[] row = new String[USER_SIZE];
        row[USER_NAME] = username;
        row[USER_DISPLAY] = user.getString("name", "");
        result.addElement(row);
      }
    } catch (Exception e) {
    }
    return result;
  }

  /** Parses the chapter list into rows laid out with the {@code PART_*} indexes. */
  public static Vector parseParts(String json) {
    try {
      return parseParts(JSON.getObject(json));
    } catch (Exception e) {
      return new Vector();
    }
  }

  private static Vector parseParts(JSONObject story) {
    Vector result = new Vector();
    try {
      JSONArray parts = story.getArray("parts");
      if (parts == null) {
        return result;
      }
      for (int i = 0; i < parts.size(); i++) {
        JSONObject part = parts.getObject(i);
        if (part == null) {
          continue;
        }
        String id = part.getString("id", "");
        if (id.length() == 0) {
          continue;
        }
        String[] row = new String[PART_SIZE];
        row[PART_ID] = id;
        row[PART_TITLE] = part.getString("title", "");
        result.addElement(row);
      }
    } catch (Exception e) {
    }
    return result;
  }

  /** Parses the comments endpoint into rows laid out with the {@code COMMENT_*} indexes. */
  public static Vector parseComments(String json) {
    Vector result = new Vector();
    try {
      JSONArray comments = JSON.getObject(json).getArray("comments");
      if (comments == null) {
        return result;
      }
      for (int i = 0; i < comments.size(); i++) {
        JSONObject comment = comments.getObject(i);
        if (comment == null) {
          continue;
        }
        String author = "";
        try {
          JSONObject user = comment.getObject("user");
          if (user != null) {
            author = user.getString("name", "");
          }
        } catch (Exception ignored) {
        }
        String id = "";
        try {
          JSONObject commentId = comment.getObject("commentId");
          if (commentId != null) {
            id = commentId.getString("resourceId", "");
          }
        } catch (Exception ignored) {
        }
        if (author.length() == 0) {
          author = Lang.tr("wattpad.unknown_author");
        }
        int likes = 0;
        try {
          JSONObject sentiments = comment.getObject("sentiments");
          if (sentiments != null) {
            JSONObject like = sentiments.getObject(":like:");
            if (like != null) {
              likes = like.getInt("count", 0);
            }
          }
        } catch (Exception ignored) {
        }
        String[] row = new String[COMMENT_SIZE];
        row[COMMENT_ID] = id;
        row[COMMENT_AUTHOR] = author;
        row[COMMENT_BODY] = HtmlText.toText(comment.getString("text", ""));
        row[COMMENT_CREATED] = comment.getString("created", "");
        row[COMMENT_LIKES] = Integer.toString(likes);
        row[COMMENT_REPLIES] = Integer.toString(comment.getInt("replyCount", 0));
        result.addElement(row);
      }
    } catch (Exception e) {
    }
    return result;
  }

  /** Cursor for the next page of comments, or an empty string on the last page. */
  public static String parseCommentsAfter(String json) {
    try {
      JSONObject pagination = JSON.getObject(json).getObject("pagination");
      if (pagination != null) {
        JSONObject after = pagination.getObject("after");
        if (after != null) {
          String id = after.getString("resourceId", "");
          return id == null ? "" : id;
        }
      }
    } catch (Exception e) {
    }
    return "";
  }

  /** Short date (YYYY-MM-DD) of a comment, or the original value when it is not ISO formatted. */
  public static String commentDate(String created) {
    if (created == null) {
      return "";
    }
    return created.length() > 10 ? created.substring(0, 10) : created;
  }

  /** One comment row rendered for a list. */
  public static String commentLabel(String[] comment) {
    StringBuffer label = new StringBuffer();
    label.append(comment[COMMENT_AUTHOR]);
    int likes = intValue(comment[COMMENT_LIKES]);
    if (likes > 0) {
      label.append(" (").append(likes).append(')');
    }
    int replies = intValue(comment[COMMENT_REPLIES]);
    if (replies > 0) {
      label
          .append(" - ")
          .append(Lang.tr("wattpad.replies_count", Integer.toString(replies)));
    }
    String body = comment[COMMENT_BODY];
    if (body == null || body.length() == 0) {
      body = Lang.tr("wattpad.comment_empty");
    }
    label.append('\n').append(singleLine(body, 160));
    return label.toString();
  }

  private static int intValue(String value) {
    try {
      return Integer.parseInt(value);
    } catch (Exception e) {
      return 0;
    }
  }

  private static String singleLine(String text, int max) {
    StringBuffer out = new StringBuffer();
    for (int i = 0; i < text.length() && out.length() < max; i++) {
      char c = text.charAt(i);
      if (c == '\r') {
        continue;
      }
      out.append(c == '\n' || c == '\t' ? ' ' : c);
    }
    if (out.length() >= max && text.length() > max) {
      out.append("...");
    }
    return out.toString().trim();
  }

  /** Parses the similar stories (recommendations) endpoint. */
  public static Vector parseRecommendations(String json, boolean includeMature) {
    Vector result = new Vector();
    try {
      JSONArray recs = JSON.getArray(json);
      if (recs == null) {
        return result;
      }
      for (int i = 0; i < recs.size(); i++) {
        JSONObject story = recs.getObject(i);
        if (story == null) {
          continue;
        }
        boolean mature = story.getBoolean("mature", false);
        if (mature && !includeMature) {
          continue;
        }
        String id = story.getString("id", "");
        if (id.length() == 0) {
          continue;
        }
        String[] row = new String[STORY_SIZE];
        row[STORY_ID] = id;
        row[STORY_TITLE] = story.getString("title", Lang.tr("wattpad.title"));
        row[STORY_AUTHOR] = authorOf(story);
        row[STORY_PARTS] = Integer.toString(story.getInt("numParts", 0));
        row[STORY_MATURE] = mature ? "1" : "0";
        row[STORY_COVER] = story.getString("cover", "");
        result.addElement(row);
      }
    } catch (Exception e) {
    }
    return result;
  }

  /** Multi-line public profile of a user. */
  public static String parseUserDetails(String json) {
    StringBuffer sb = new StringBuffer();
    try {
      JSONObject user = JSON.getObject(json);
      String name = user.getString("name", "");
      String username = user.getString("username", "");
      sb.append(name.length() == 0 ? username : name).append('\n');
      if (username.length() > 0) {
        sb.append('@').append(username).append('\n');
      }
      String bio = user.getString("description", "");
      if (bio == null || bio.trim().length() == 0) {
        bio = Lang.tr("wattpad.author_no_bio");
      }
      sb.append('\n').append(bio.trim()).append('\n');
      appendLine(sb, Lang.tr("wattpad.author_followers"), Long.toString(user.getLong("numFollowers", 0)));
      appendLine(sb, Lang.tr("wattpad.author_votes"), Long.toString(user.getLong("votesReceived", 0)));
      appendLine(
          sb,
          Lang.tr("wattpad.author_published"),
          Integer.toString(user.getInt("numStoriesPublished", 0)));
      String created = user.getString("createDate", "");
      if (created.length() > 10) {
        created = created.substring(0, 10);
      }
      appendLine(sb, Lang.tr("wattpad.author_joined"), created);
      String language = languageNameOf(user);
      if (language != null) {
        appendLine(sb, Lang.tr("wattpad.author_language"), language);
      }
      appendLine(
          sb,
          Lang.tr("wattpad.author_verified"),
          user.getBoolean("verified", false) ? Lang.tr("wattpad.yes") : Lang.tr("wattpad.no"));
    } catch (Exception e) {
    }
    return sb.toString();
  }


  /** Label shown for a chapter row: "{index}. {title}", falling back to a generic chapter name. */
  public static String chapterLabel(int index, String title) {
    String label = title == null ? "" : title.trim();
    if (label.length() == 0) {
      label = Lang.tr("wattpad.chapter") + " " + (index + 1);
    }
    return (index + 1) + ". " + label;
  }
}
