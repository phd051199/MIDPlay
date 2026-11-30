package midplay.store;

import cc.nnproject.json.JSON;
import cc.nnproject.json.JSONArray;
import cc.nnproject.json.JSONObject;
import java.util.Vector;
import midplay.net.YoutubeApi;

/**
 * Local YouTube favorites: a single flat list of compact video rows. Only the metadata shown in the
 * search result is stored; the audio itself stays online until the user downloads it.
 */
public final class YoutubeFavoritesManager {
  public static final int SUCCESS = 0;
  public static final int ALREADY_EXISTS = 1;
  public static final int FAILED = 2;

  private static YoutubeFavoritesManager instance;

  public static synchronized YoutubeFavoritesManager getInstance() {
    if (instance == null) {
      instance = new YoutubeFavoritesManager();
    }
    return instance;
  }

  private final JsonRecordStore storage = new JsonRecordStore("youtube_fav_videos", 1, "[]");
  private JSONArray videos;

  private YoutubeFavoritesManager() {}

  /** Saved videos, most recently saved first. */
  public Vector getVideos() {
    Vector result = new Vector();
    JSONArray items = videos();
    for (int i = 0; i < items.size(); i++) {
      String[] row = readVideo(items.getObject(i));
      if (row != null) {
        result.addElement(row);
      }
    }
    return result;
  }

  public boolean isSaved(String id) {
    return id != null && indexOf(videos(), id) >= 0;
  }

  public int saveVideo(String[] video) {
    if (video == null || video[YoutubeApi.VIDEO_ID].length() == 0) {
      return FAILED;
    }
    String id = video[YoutubeApi.VIDEO_ID];
    if (isSaved(id)) {
      return ALREADY_EXISTS;
    }
    JSONArray next = new JSONArray();
    next.add(writeVideo(video));
    JSONArray current = videos();
    for (int i = 0; i < current.size(); i++) {
      next.add(current.getObject(i));
    }
    return save(next) ? SUCCESS : FAILED;
  }

  public boolean removeVideo(String id) {
    if (id == null) {
      return false;
    }
    JSONArray current = videos();
    JSONArray next = new JSONArray();
    boolean removed = false;
    for (int i = 0; i < current.size(); i++) {
      JSONObject item = current.getObject(i);
      if (id.equals(item.getString("id", ""))) {
        removed = true;
      } else {
        next.add(item);
      }
    }
    if (removed) {
      save(next);
    }
    return removed;
  }

  public void clear() {
    save(new JSONArray());
  }

  private static JSONObject writeVideo(String[] video) {
    JSONObject item = new JSONObject();
    item.put("id", video[YoutubeApi.VIDEO_ID]);
    item.put("ti", video[YoutubeApi.VIDEO_TITLE]);
    item.put("ch", video[YoutubeApi.VIDEO_CHANNEL]);
    item.put("ci", video[YoutubeApi.VIDEO_CHANNEL_ID]);
    item.put("du", video[YoutubeApi.VIDEO_DURATION]);
    item.put("me", video[YoutubeApi.VIDEO_META]);
    return item;
  }

  private static String[] readVideo(JSONObject item) {
    if (item == null) {
      return null;
    }
    String id = item.getString("id", "");
    if (id.length() == 0) {
      return null;
    }
    return YoutubeApi.createVideo(
        id,
        item.getString("ti", ""),
        item.getString("ch", ""),
        item.getString("ci", ""),
        item.getString("du", ""),
        item.getString("me", ""));
  }

  private static int indexOf(JSONArray items, String id) {
    for (int i = 0; i < items.size(); i++) {
      try {
        if (id.equals(items.getObject(i).getString("id", ""))) {
          return i;
        }
      } catch (Exception e) {
      }
    }
    return -1;
  }

  private JSONArray videos() {
    if (videos == null) {
      try {
        videos = JSON.getArray(storage.load());
      } catch (Exception e) {
        videos = new JSONArray();
      }
    }
    return videos;
  }

  // The in-memory array is the source of truth; the whole document is written by the background
  // writer so a large favorites list never stalls the UI thread.
  private boolean save(JSONArray next) {
    videos = next;
    storage.saveAsync(next.toString());
    return true;
  }
}
