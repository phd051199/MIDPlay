package midplay.store;

import cc.nnproject.json.JSON;
import cc.nnproject.json.JSONArray;
import cc.nnproject.json.JSONObject;
import java.util.Vector;
import midplay.net.BlueskyApi;

public final class BlueskyFavoritesManager {
  public static final int SUCCESS = 0;
  public static final int ALREADY_EXISTS = 1;
  public static final int FAILED = 2;
  private static BlueskyFavoritesManager instance;
  public static synchronized BlueskyFavoritesManager getInstance() {
    if (instance == null) instance = new BlueskyFavoritesManager();
    return instance;
  }
  private final JsonRecordStore storage = new JsonRecordStore("bsky_fav_posts", 1, "[]");
  private JSONArray posts;
  private BlueskyFavoritesManager() {}

  public synchronized Vector getPosts() {
    Vector r = new Vector(); JSONArray arr = posts(); 
    for (int i=0;i<arr.size();i++) { String[] p = readPost(arr.getObject(i)); if (p!=null) r.addElement(p); }
    return r;
  }
  public synchronized int addPost(String[] post) {
    if (post == null || post[BlueskyApi.POST_URI] == null) return FAILED;
    JSONArray arr = posts();
    for (int i=0;i<arr.size();i++) { JSONObject o = arr.getObject(i); if (o!=null && post[BlueskyApi.POST_URI].equals(o.getString("uri",""))) return ALREADY_EXISTS; }
    JSONArray next = new JSONArray(); next.add(toJson(post));
    for (int i=0;i<arr.size();i++) next.add(arr.get(i));
    posts = next; return save() ? SUCCESS : FAILED;
  }
  public synchronized boolean removePost(String uri) {
    if (uri == null) return false; JSONArray arr = posts(); JSONArray next = new JSONArray(); boolean removed=false;
    for (int i=0;i<arr.size();i++) { JSONObject o = arr.getObject(i); if (o!=null && uri.equals(o.getString("uri",""))) { removed=true; continue; } next.add(o); }
    if (!removed) return false; posts = next; return save();
  }
  public synchronized boolean clear() { posts = new JSONArray(); return save(); }
  public synchronized int size() { return posts().size(); }

  private JSONArray posts() {
    if (posts == null) {
      try { String raw = storage.load(); if (raw!=null && raw.length()>0) posts = JSON.getArray(raw); } catch (Exception e) {}
      if (posts == null) posts = new JSONArray();
    }
    return posts;
  }
  private boolean save() { try { storage.save(posts().toString()); return true; } catch (Exception e) { return false; } }
  private JSONObject toJson(String[] p) {
    JSONObject o = new JSONObject();
    o.put("uri", p[BlueskyApi.POST_URI]); o.put("cid", p[BlueskyApi.POST_CID]); o.put("rk", p[BlueskyApi.POST_RKEY]);
    o.put("au", p[BlueskyApi.POST_AUTHOR_HANDLE]); o.put("dn", p[BlueskyApi.POST_AUTHOR_NAME]); o.put("av", p[BlueskyApi.POST_AUTHOR_AVATAR]);
    o.put("tx", p[BlueskyApi.POST_TEXT]); o.put("dt", p[BlueskyApi.POST_DATE]);
    o.put("lk", parseInt(p[BlueskyApi.POST_LIKES])); o.put("rp", parseInt(p[BlueskyApi.POST_REPOSTS])); o.put("re", parseInt(p[BlueskyApi.POST_REPLIES]));
    o.put("img", p[BlueskyApi.POST_IMAGE]); o.put("imgf", p[BlueskyApi.POST_IMAGE_FULL]);
    return o;
  }
  private String[] readPost(JSONObject o) {
    if (o == null) return null; String uri=o.getString("uri",""); if (uri==null||uri.length()==0) return null;
    String[] row = new String[BlueskyApi.POST_SIZE];
    row[BlueskyApi.POST_URI]=uri; row[BlueskyApi.POST_CID]=o.getString("cid",""); row[BlueskyApi.POST_RKEY]=o.getString("rk","");
    row[BlueskyApi.POST_AUTHOR_HANDLE]=o.getString("au",""); row[BlueskyApi.POST_AUTHOR_NAME]=o.getString("dn",""); row[BlueskyApi.POST_AUTHOR_AVATAR]=o.getString("av","");
    row[BlueskyApi.POST_TEXT]=o.getString("tx",""); row[BlueskyApi.POST_DATE]=o.getString("dt","");
    row[BlueskyApi.POST_LIKES]=String.valueOf(o.getInt("lk",0)); row[BlueskyApi.POST_REPOSTS]=String.valueOf(o.getInt("rp",0)); row[BlueskyApi.POST_REPLIES]=String.valueOf(o.getInt("re",0));
    row[BlueskyApi.POST_IMAGE]=o.getString("img",""); row[BlueskyApi.POST_IMAGE_FULL]=o.getString("imgf","");
    row[BlueskyApi.POST_MY_LIKE]=""; row[BlueskyApi.POST_MY_REPOST]=""; return row;
  }
  private int parseInt(String v){ try { return Integer.parseInt(v); } catch(Exception e){ return 0; } }
}
