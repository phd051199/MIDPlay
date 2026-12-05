package midplay.store;

import cc.nnproject.json.JSON;
import cc.nnproject.json.JSONArray;
import cc.nnproject.json.JSONObject;
import java.util.Vector;

public final class BlueskyAccountsManager {
  public static final int ACCOUNT_TOKEN = 0;
  public static final int ACCOUNT_HANDLE = 1;
  public static final int ACCOUNT_DID = 2;
  public static final int ACCOUNT_SIZE = 3;

  private static BlueskyAccountsManager instance;
  public static synchronized BlueskyAccountsManager getInstance() {
    if (instance == null) instance = new BlueskyAccountsManager();
    return instance;
  }

  private final JsonRecordStore storage = new JsonRecordStore("bsky_accounts", 1, "");
  private JSONObject data;
  private BlueskyAccountsManager() {}

  private JSONObject data() {
    if (data == null) {
      try { String raw = storage.load(); if (raw != null && raw.length() > 0) data = JSON.getObject(raw); } catch (Exception e) {}
      if (data == null) { data = new JSONObject(); data.put("active", ""); data.put("items", new JSONArray()); }
    }
    return data;
  }
  private JSONArray items() {
    JSONArray items = null; try { items = data().getArray("items"); } catch (Exception e) {}
    if (items == null) { items = new JSONArray(); data().put("items", items); }
    return items;
  }
  public Vector getAccounts() {
    Vector result = new Vector(); JSONArray items = items();
    for (int i=0;i<items.size();i++) {
      JSONObject item = items.getObject(i); if (item == null) continue;
      String token = item.getString("t",""); if (token == null || token.length()==0) continue;
      String[] row = new String[ACCOUNT_SIZE];
      row[ACCOUNT_TOKEN]=token; row[ACCOUNT_HANDLE]=item.getString("h",""); row[ACCOUNT_DID]=item.getString("d","");
      result.addElement(row);
    }
    return result;
  }
  public boolean hasAccounts() { return getAccounts().size() > 0; }
  public String getActiveToken() { String t = data().getString("active",""); return t==null?"":t; }
  public String getActiveHandle() {
    String token = getActiveToken(); if (token.length()==0) return "";
    Vector a = getAccounts();
    for (int i=0;i<a.size();i++) { String[] r=(String[])a.elementAt(i); if (token.equals(r[ACCOUNT_TOKEN])) return r[ACCOUNT_HANDLE]; }
    return "";
  }
  public boolean isActive(String token) { return token!=null && token.length()>0 && token.equals(getActiveToken()); }
  public void addAccount(String token, String handle, String did) {
    if (token == null || token.length()==0) return;
    JSONArray next = new JSONArray(); JSONArray old = items();
    for (int i=0;i<old.size();i++) { JSONObject item = old.getObject(i); if (item==null) continue; if (token.equals(item.getString("t",""))) continue; next.add(item); }
    JSONObject a = new JSONObject(); a.put("t", token); a.put("h", handle==null?"":handle); a.put("d", did==null?"":did);
    next.add(a); data().put("items", next); data().put("active", token); save();
  }
  public void setActive(String token) { data().put("active", token==null?"":token); save(); }
  public void removeAccount(String token) {
    if (token == null || token.length()==0) return;
    JSONArray next = new JSONArray(); JSONArray old = items();
    for (int i=0;i<old.size();i++) { JSONObject item = old.getObject(i); if (item==null || token.equals(item.getString("t",""))) continue; next.add(item); }
    data().put("items", next);
    if (token.equals(getActiveToken())) {
      String rep=""; if (next.size()>0) { JSONObject first=next.getObject(0); rep=first==null?"":first.getString("t",""); }
      data().put("active", rep);
    }
    save();
  }
  private void save() { storage.saveAsync(data().toString()); }
}
