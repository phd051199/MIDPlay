package midplay.store;

public final class BlueskySearchHistoryManager extends SearchHistoryStore {
  private static BlueskySearchHistoryManager instance;
  public static BlueskySearchHistoryManager getInstance() {
    if (instance == null) instance = new BlueskySearchHistoryManager();
    return instance;
  }
  private BlueskySearchHistoryManager() { super("bluesky_search_history"); }
}
