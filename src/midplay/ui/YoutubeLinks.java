package midplay.ui;

import java.util.Vector;
import midplay.MIDPlay;
import midplay.net.HttpTextOperation;
import midplay.net.YoutubeApi;
import midplay.ui.screen.YoutubeResultsScreen;
import midplay.ui.screen.YoutubeScreen;
import midplay.ui.screen.YoutubeVideoScreen;
import midplay.util.Lang;

/**
 * Opens YouTube links inside the bundled S60Tube client. Video links open the video detail screen,
 * search result links open the matching search, and any other YouTube link opens the start screen.
 */
public final class YoutubeLinks {
  private YoutubeLinks() {}

  /** True when the URL points at YouTube, one of its subdomains, or youtu.be. */
  public static boolean isYoutube(String url) {
    return YoutubeApi.isYoutube(url);
  }

  public static void open(final Navigator navigator, String url) {
    String id = YoutubeApi.extractVideoId(url);
    if (id != null) {
      openVideo(navigator, id);
      return;
    }
    String query = YoutubeApi.extractSearchQuery(url);
    if (query.length() > 0) {
      YoutubeResultsScreen.open(navigator, query);
      return;
    }
    navigator.forward(new YoutubeScreen(navigator));
  }

  /** Resolves the title and channel through S60Tube before showing the detail screen. */
  private static void openVideo(final Navigator navigator, final String id) {
    navigator.showLoadingAlert(Lang.tr("youtube.loading"));
    MIDPlay.startOperation(
        new HttpTextOperation(
            YoutubeApi.searchUrl(id),
            new HttpTextOperation.Listener() {
              public void onText(final String response) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        Vector items = YoutubeApi.parseVideos(response);
                        String[] video = findVideo(items, id);
                        if (video == null) {
                          video = YoutubeApi.createVideo(id, id, "", "", "", "");
                        }
                        navigator.forward(new YoutubeVideoScreen(navigator, video));
                      }
                    });
              }

              public void onError(Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        navigator.forward(
                            new YoutubeVideoScreen(
                                navigator, YoutubeApi.createVideo(id, id, "", "", "", "")));
                      }
                    });
              }
            }));
  }

  private static String[] findVideo(Vector items, String id) {
    for (int i = 0; i < items.size(); i++) {
      String[] row = (String[]) items.elementAt(i);
      if (row != null && id.equals(row[YoutubeApi.VIDEO_ID])) {
        return row;
      }
    }
    return null;
  }
}
