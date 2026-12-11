package midplay.store;

import cc.nnproject.json.JSON;
import cc.nnproject.json.JSONArray;
import cc.nnproject.json.JSONObject;
import java.util.Vector;

/**
 * Pinterest accounts kept on the device. Only the proxy session token and the Pinterest username
 * are stored; the password (when the password flow is used) never reaches the phone. Several
 * accounts can coexist because the proxy is public and sessions are keyed by token, not by IP.
 */
public final class PinterestAccountsManager {
  /** Compact account row indexes. */
  public static final int ACCOUNT_TOKEN = 0;
  public static final int ACCOUNT_USER = 1;
  public static final int ACCOUNT_SIZE = 2;

  private static PinterestAccountsManager instance;

  public static synchronized PinterestAccountsManager getInstance() {
    if (instance == null) {
      instance = new PinterestAccountsManager();
    }
    return instance;
  }

  private final JsonRecordStore storage = new JsonRecordStore("pinterest_accounts", 1, "");
  private JSONObject data;

  private PinterestAccountsManager() {}

  private JSONObject data() {
    if (data == null) {
      try {
        String raw = storage.load();
        if (raw != null && raw.length() > 0) {
          data = JSON.getObject(raw);
        }
      } catch (Exception e) {
      }
      if (data == null) {
        data = new JSONObject();
        data.put("active", "");
        data.put("items", new JSONArray());
      }
    }
    return data;
  }

  private JSONArray items() {
    JSONArray items = null;
    try {
      items = data().getArray("items");
    } catch (Exception e) {
      items = null;
    }
    if (items == null) {
      items = new JSONArray();
      data().put("items", items);
    }
    return items;
  }

  /** Accounts as {token, username} rows, in the order they were added. */
  public Vector getAccounts() {
    Vector result = new Vector();
    JSONArray items = items();
    for (int i = 0; i < items.size(); i++) {
      JSONObject item = items.getObject(i);
      if (item == null) {
        continue;
      }
      String token = item.getString("t", "");
      if (token == null || token.length() == 0) {
        continue;
      }
      String[] row = new String[ACCOUNT_SIZE];
      row[ACCOUNT_TOKEN] = token;
      row[ACCOUNT_USER] = item.getString("u", "");
      result.addElement(row);
    }
    return result;
  }

  public boolean hasAccounts() {
    return getAccounts().size() > 0;
  }

  public String getActiveToken() {
    String token = data().getString("active", "");
    return token == null ? "" : token;
  }

  public String getActiveUser() {
    String token = getActiveToken();
    if (token.length() == 0) {
      return "";
    }
    Vector accounts = getAccounts();
    for (int i = 0; i < accounts.size(); i++) {
      String[] row = (String[]) accounts.elementAt(i);
      if (token.equals(row[ACCOUNT_TOKEN])) {
        return row[ACCOUNT_USER];
      }
    }
    return "";
  }

  public boolean isActive(String token) {
    return token != null && token.length() > 0 && token.equals(getActiveToken());
  }

  public void addAccount(String token, String username) {
    if (token == null || token.length() == 0) {
      return;
    }
    String user = username == null ? "" : username;
    JSONArray next = new JSONArray();
    JSONArray old = items();
    for (int i = 0; i < old.size(); i++) {
      JSONObject item = old.getObject(i);
      if (item == null) {
        continue;
      }
      // Re-adding an existing token refreshes its username instead of duplicating it.
      if (token.equals(item.getString("t", ""))) {
        continue;
      }
      next.add(item);
    }
    JSONObject account = new JSONObject();
    account.put("t", token);
    account.put("u", user);
    next.add(account);
    data().put("items", next);
    data().put("active", token);
    save();
  }

  public void setActive(String token) {
    data().put("active", token == null ? "" : token);
    save();
  }

  public void removeAccount(String token) {
    if (token == null || token.length() == 0) {
      return;
    }
    JSONArray next = new JSONArray();
    JSONArray old = items();
    for (int i = 0; i < old.size(); i++) {
      JSONObject item = old.getObject(i);
      if (item == null || token.equals(item.getString("t", ""))) {
        continue;
      }
      next.add(item);
    }
    data().put("items", next);
    if (token.equals(getActiveToken())) {
      String replacement = "";
      if (next.size() > 0) {
        JSONObject first = next.getObject(0);
        replacement = first == null ? "" : first.getString("t", "");
      }
      data().put("active", replacement);
    }
    save();
  }

  public void clearActive() {
    data().put("active", "");
    save();
  }

  private void save() {
    storage.saveAsync(data().toString());
  }
}
