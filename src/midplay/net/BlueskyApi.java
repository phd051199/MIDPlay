package midplay.net;

import cc.nnproject.json.JSON;
import cc.nnproject.json.JSONArray;
import cc.nnproject.json.JSONObject;
import java.util.Vector;
import midplay.store.BlueskyAccountsManager;
import midplay.store.Configuration;
import midplay.store.SettingsManager;
import midplay.util.Utils;

/** URLs and compact parsing for the Bluesky proxy at opentty.fun/bsky.php. */
public final class BlueskyApi {
  public static final int PROFILE_DID = 0;
  public static final int PROFILE_HANDLE = 1;
  public static final int PROFILE_NAME = 2;
  public static final int PROFILE_DESC = 3;
  public static final int PROFILE_AVATAR = 4;
  public static final int PROFILE_BANNER = 5;
  public static final int PROFILE_FOLLOWERS = 6;
  public static final int PROFILE_FOLLOWING = 7;
  public static final int PROFILE_POSTS = 8;
  public static final int PROFILE_FOLLOW_URI = 9;
  public static final int PROFILE_SIZE = 10;

  public static final int POST_URI = 0;
  public static final int POST_CID = 1;
  public static final int POST_RKEY = 2;
  public static final int POST_AUTHOR_HANDLE = 3;
  public static final int POST_AUTHOR_NAME = 4;
  public static final int POST_AUTHOR_AVATAR = 5;
  public static final int POST_TEXT = 6;
  public static final int POST_DATE = 7;
  public static final int POST_LIKES = 8;
  public static final int POST_REPOSTS = 9;
  public static final int POST_REPLIES = 10;
  public static final int POST_IMAGE = 11;
  public static final int POST_IMAGE_FULL = 12;
  public static final int POST_MY_LIKE = 13;
  public static final int POST_MY_REPOST = 14;
  public static final int POST_SIZE = 15;

  private BlueskyApi() {}

  private static String apiBase() {
    String base = SettingsManager.getInstance().getBlueskyApiUrl();
    if (base == null || base.length() == 0) base = Configuration.DEFAULT_BLUESKY_API_URL;
    int hash = base.indexOf('#'); if (hash >= 0) base = base.substring(0, hash);
    return base;
  }
  private static String apiQuery(String params) {
    String base = apiBase();
    return base + (base.indexOf('?') >= 0 ? "&" : "?") + params;
  }
  private static void appendToken(StringBuffer url) {
    String token = BlueskyAccountsManager.getInstance().getActiveToken();
    if (token != null && token.length() > 0) url.append("&t=").append(Utils.urlEncode(token));
  }
  private static void appendCursor(StringBuffer url, String c) {
    if (c != null && c.length() > 0) url.append("&c=").append(Utils.urlEncode(c));
  }
  private static int pageSize() { return SettingsManager.getInstance().getBlueskyPostsPerPage(); }

  public static boolean hasSession() {
    String t = BlueskyAccountsManager.getInstance().getActiveToken();
    return t != null && t.length() > 0;
  }

  public static String searchUsersUrl(String q, String cursor) {
    StringBuffer u = new StringBuffer(apiQuery("op=searchusers&n=" + pageSize() + "&q=" + Utils.urlEncode(q)));
    appendCursor(u, cursor); return u.toString();
  }
  public static String searchPostsUrl(String q, String cursor) {
    StringBuffer u = new StringBuffer(apiQuery("op=searchposts&n=" + pageSize() + "&q=" + Utils.urlEncode(q)));
    appendCursor(u, cursor); return u.toString();
  }
  public static String profileUrl(String actor) {
    StringBuffer u = new StringBuffer(apiQuery("op=profile&actor=" + Utils.urlEncode(actor)));
    appendToken(u); return u.toString();
  }
  public static String authorFeedUrl(String actor, String cursor) {
    StringBuffer u = new StringBuffer(apiQuery("op=authorfeed&n=" + pageSize() + "&actor=" + Utils.urlEncode(actor)));
    appendToken(u); appendCursor(u, cursor); return u.toString();
  }
  public static String postUrl(String actor, String rkey) {
    StringBuffer u = new StringBuffer(apiQuery("op=post&actor=" + Utils.urlEncode(actor) + "&rkey=" + Utils.urlEncode(rkey)));
    appendToken(u); return u.toString();
  }
  public static String timelineUrl(String cursor) {
    StringBuffer u = new StringBuffer(apiQuery("op=timeline&n=" + pageSize()));
    appendToken(u); appendCursor(u, cursor); return u.toString();
  }
  public static String loginUrl() { return apiQuery("op=login"); }
  public static String loginBody(String id, String password) {
    return "identifier=" + Utils.urlEncode(id) + "&password=" + Utils.urlEncode(password);
  }
  public static String logoutUrl() { StringBuffer u=new StringBuffer(apiQuery("op=logout")); appendToken(u); return u.toString(); }
  public static String meUrl() { StringBuffer u=new StringBuffer(apiQuery("op=me")); appendToken(u); return u.toString(); }
  public static String likeUrl(String uri, String cid) { StringBuffer u=new StringBuffer(apiQuery("op=like&uri="+Utils.urlEncode(uri)+"&cid="+Utils.urlEncode(cid))); appendToken(u); return u.toString(); }
  public static String unlikeUrl(String likeUri) { StringBuffer u=new StringBuffer(apiQuery("op=unlike&likeUri="+Utils.urlEncode(likeUri))); appendToken(u); return u.toString(); }
  public static String repostUrl(String uri, String cid) { StringBuffer u=new StringBuffer(apiQuery("op=repost&uri="+Utils.urlEncode(uri)+"&cid="+Utils.urlEncode(cid))); appendToken(u); return u.toString(); }
  public static String unrepostUrl(String repostUri) { StringBuffer u=new StringBuffer(apiQuery("op=unrepost&repostUri="+Utils.urlEncode(repostUri))); appendToken(u); return u.toString(); }
  public static String followUrl(String did) { StringBuffer u=new StringBuffer(apiQuery("op=follow&did="+Utils.urlEncode(did))); appendToken(u); return u.toString(); }
  public static String unfollowUrl(String followUri) { StringBuffer u=new StringBuffer(apiQuery("op=unfollow&followUri="+Utils.urlEncode(followUri))); appendToken(u); return u.toString(); }
  public static String createPostUrl() { StringBuffer u=new StringBuffer(apiQuery("op=createpost")); appendToken(u); return u.toString(); }
  public static String createPostBody(String text) { return "text=" + Utils.urlEncode(text); }
  public static String deletePostUrl() { StringBuffer u=new StringBuffer(apiQuery("op=deletepost")); appendToken(u); return u.toString(); }
  public static String deletePostBody(String uri) { return "uri=" + Utils.urlEncode(uri); }
  public static String saveProfileUrl() { StringBuffer u=new StringBuffer(apiQuery("op=saveprofile")); appendToken(u); return u.toString(); }
  public static String saveProfileBody(String displayName, String description) { return "displayName=" + Utils.urlEncode(displayName) + "&description=" + Utils.urlEncode(description); }

  public static String imageUrl(String source) {
    if (source == null || source.length() == 0) return "";
    if (source.startsWith("http://opentty.fun/proxy.php?")) return source;
    String proxy = SettingsManager.getInstance().getBlueskyImageProxy();
    if (proxy == null || proxy.length() == 0) proxy = Configuration.DEFAULT_BLUESKY_IMAGE_PROXY;
    return proxy + Utils.urlEncode(source);
  }

  public static Vector parseProfiles(String json) {
    Vector r = new Vector();
    try {
      JSONArray it = JSON.getObject(json).getArray("it"); if (it == null) return r;
      for (int i=0;i<it.size();i++) { String[] row = readProfile(it.getObject(i)); if (row!=null) r.addElement(row); }
    } catch (Exception e) {}
    return r;
  }
  public static String[] parseProfile(String json) {
    try { return readProfile(JSON.getObject(json).getObject("u")); } catch (Exception e) { return null; }
  }
  private static String[] readProfile(JSONObject o) {
    if (o == null) return null;
    String handle = o.getString("h", ""); if (handle == null || handle.length()==0) return null;
    String[] row = new String[PROFILE_SIZE];
    row[PROFILE_DID]=o.getString("did","");
    row[PROFILE_HANDLE]=handle;
    row[PROFILE_NAME]=o.getString("dn","");
    row[PROFILE_DESC]=o.getString("de","");
    row[PROFILE_AVATAR]=o.getString("av","");
    row[PROFILE_BANNER]=o.getString("bn","");
    row[PROFILE_FOLLOWERS]=String.valueOf(o.getInt("fc",0));
    row[PROFILE_FOLLOWING]=String.valueOf(o.getInt("fg",0));
    row[PROFILE_POSTS]=String.valueOf(o.getInt("pc",0));
    row[PROFILE_FOLLOW_URI]=o.getString("mf","");
    return row;
  }
  public static Vector parsePosts(String json) {
    Vector r = new Vector();
    try {
      JSONArray it = JSON.getObject(json).getArray("it"); if (it == null) return r;
      for (int i=0;i<it.size();i++) { String[] row = readPost(it.getObject(i)); if (row!=null) r.addElement(row); }
    } catch (Exception e) {}
    return r;
  }
  private static String[] readPost(JSONObject o) {
    if (o == null) return null;
    String uri = o.getString("uri", ""); if (uri == null || uri.length()==0) return null;
    String[] row = new String[POST_SIZE];
    row[POST_URI]=uri;
    row[POST_CID]=o.getString("cid","");
    row[POST_RKEY]=o.getString("rk","");
    row[POST_AUTHOR_HANDLE]=o.getString("au","");
    row[POST_AUTHOR_NAME]=o.getString("dn","");
    row[POST_AUTHOR_AVATAR]=o.getString("av","");
    row[POST_TEXT]=o.getString("tx","");
    row[POST_DATE]=o.getString("dt","");
    row[POST_LIKES]=String.valueOf(o.getInt("lk",0));
    row[POST_REPOSTS]=String.valueOf(o.getInt("rp",0));
    row[POST_REPLIES]=String.valueOf(o.getInt("re",0));
    row[POST_IMAGE]=""; row[POST_IMAGE_FULL]="";
    try {
      JSONArray im = o.getArray("im");
      if (im != null && im.size() > 0) {
        JSONObject img = im.getObject(0);
        row[POST_IMAGE]=img.getString("t","");
        row[POST_IMAGE_FULL]=img.getString("f","");
      }
    } catch (Exception e) {}
    row[POST_MY_LIKE]=o.getString("myLike","");
    row[POST_MY_REPOST]=o.getString("myRp","");
    return row;
  }
  public static String parseCursor(String json) {
    try { String n = JSON.getObject(json).getString("nx",""); return n==null?"":n; } catch (Exception e) { return ""; }
  }
  public static String parseError(String json) {
    try { JSONObject r = JSON.getObject(json); if (r.getInt("ok",0)!=0) return ""; String e=r.getString("e",""); return e==null?"":e; } catch (Exception e) { return ""; }
  }
  public static String parseToken(String json) {
    try { String t = JSON.getObject(json).getString("t",""); return t==null?"":t; } catch (Exception e) { return ""; }
  }
  public static String parseHandle(String json) {
    try {
      JSONObject u = JSON.getObject(json).getObject("u"); if (u==null) return "";
      String h=u.getString("h",""); if(h==null||"guest".equals(h)) return ""; return h;
    } catch (Exception e) { return ""; }
  }

  public static String postLabel(String[] p) {
    String name = p[POST_AUTHOR_NAME];
    if (name == null || name.length()==0) name = p[POST_AUTHOR_HANDLE];
    String text = p[POST_TEXT]; if (text == null) text = "";
    if (text.length() > 60) text = text.substring(0,60)+"...";
    return name + ": " + text;
  }
  public static String profileLabel(String[] p) {
    String name = p[PROFILE_NAME];
    if (name == null || name.length()==0) name = p[PROFILE_HANDLE];
    return name + " (@" + p[PROFILE_HANDLE] + ")";
  }
  public static String postWebUrl(String[] p) {
    return "https://bsky.app/profile/" + p[POST_AUTHOR_HANDLE] + "/post/" + p[POST_RKEY];
  }
  public static String profileWebUrl(String[] p) {
    return "https://bsky.app/profile/" + p[PROFILE_HANDLE];
  }
}
