package midplay.store;

/** Recent YouTube search terms, most recent first, persisted across sessions. */
public final class YoutubeSearchHistoryManager extends SearchHistoryStore {
  private static YoutubeSearchHistoryManager instance;

  public static YoutubeSearchHistoryManager getInstance() {
    if (instance == null) {
      instance = new YoutubeSearchHistoryManager();
    }
    return instance;
  }

  private YoutubeSearchHistoryManager() {
    super("youtube_search_history");
  }
}
