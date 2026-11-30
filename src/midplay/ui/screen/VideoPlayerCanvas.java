package midplay.ui.screen;

import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Graphics;
import javax.microedition.media.Manager;
import javax.microedition.media.Player;
import javax.microedition.media.PlayerListener;
import javax.microedition.media.control.VideoControl;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.util.Lang;
import midplay.util.Utils;

/**
 * Experimental video player. It asks the MIDPlay server for a small 3GP/H.263 stream of a YouTube
 * video and renders it with JSR-135 {@link VideoControl}. Devices without video support show a
 * friendly error instead of crashing.
 */
public final class VideoPlayerCanvas extends Canvas implements CommandListener, PlayerListener {
  private static final long NO_TIME = Long.MIN_VALUE;

  private final Navigator navigator;
  private final String url;
  private final Command pauseCommand;
  private final Command resumeCommand;

  private Player player;
  private VideoControl videoControl;
  private long pausedAt = NO_TIME;
  private boolean closed;
  private boolean started;
  private boolean displayInitialized;
  private String status;

  public VideoPlayerCanvas(String title, String url, Navigator navigator) {
    setTitle(title);
    this.url = url;
    this.navigator = navigator;
    this.status = Lang.tr("youtube.video_loading");
    pauseCommand = new Command(Lang.tr("youtube.video_pause"), Command.SCREEN, 2);
    resumeCommand = new Command(Lang.tr("youtube.video_resume"), Command.SCREEN, 2);
    addCommand(Commands.back());
    addCommand(pauseCommand);
    setCommandListener(this);
  }

  public void commandAction(Command command, Displayable displayable) {
    if (command == Commands.back()) {
      closeAndBack();
    } else if (command == pauseCommand) {
      pause();
    } else if (command == resumeCommand) {
      resume();
    }
  }

  public void playerUpdate(Player source, String event, Object data) {
    if (event == PlayerListener.END_OF_MEDIA) {
      closeAndBack();
    } else if (event == PlayerListener.ERROR) {
      fail(data == null ? "" : data.toString());
    }
  }

  protected void paint(Graphics graphics) {
    graphics.setColor(0x000000);
    graphics.fillRect(0, 0, getWidth(), getHeight());
    if (status != null && status.length() > 0) {
      graphics.setColor(0xFFFFFF);
      graphics.drawString(
          status, getWidth() / 2, getHeight() / 2, Graphics.HCENTER | Graphics.BASELINE);
    }
  }

  protected void keyPressed(int keycode) {
    if (getGameAction(keycode) == FIRE) {
      togglePause();
    }
  }

  protected void hideNotify() {
    pause();
  }

  protected void showNotify() {
    if (!started) {
      started = true;
      startPlayback();
    }
  }

  protected void sizeChanged(int width, int height) {
    placeVideo();
  }

  private void startPlayback() {
    new Thread(
            new Runnable() {
              public void run() {
                openPlayer();
              }
            })
        .start();
  }

  private void openPlayer() {
    Player opened = null;
    try {
      opened = Manager.createPlayer(url);
      opened.addPlayerListener(this);
      opened.realize();
      VideoControl control = (VideoControl) opened.getControl("VideoControl");
      if (control == null) {
        throw new Exception(Lang.tr("youtube.video_unsupported"));
      }
      synchronized (this) {
        if (closed) {
          Utils.closePlayerQuietly(opened, this);
          return;
        }
        player = opened;
        videoControl = control;
        opened.prefetch();
      }
      navigator.callSerially(
          new Runnable() {
            public void run() {
              status = null;
              placeVideo();
              startPlayer();
              updatePauseCommands();
              repaint();
            }
          });
    } catch (final Exception e) {
      Utils.closePlayerQuietly(opened, this);
      fail(e.getMessage() == null ? e.toString() : e.getMessage());
    }
  }

  /** Sizes and shows the video area once the canvas has a real size. */
  private void placeVideo() {
    VideoControl control;
    synchronized (this) {
      control = videoControl;
    }
    if (control == null || closed) {
      return;
    }
    try {
      if (!displayInitialized) {
        control.initDisplayMode(VideoControl.USE_DIRECT_VIDEO, this);
        displayInitialized = true;
      }
      int sourceWidth = control.getSourceWidth();
      int sourceHeight = control.getSourceHeight();
      int canvasWidth = getWidth();
      int canvasHeight = getHeight();
      int videoWidth = sourceWidth;
      int videoHeight = sourceHeight;
      if (sourceWidth > 0 && sourceHeight > 0 && canvasWidth > 0 && canvasHeight > 0) {
        videoWidth = canvasWidth;
        videoHeight = sourceHeight * canvasWidth / sourceWidth;
        if (videoHeight > canvasHeight) {
          videoHeight = canvasHeight;
          videoWidth = sourceWidth * canvasHeight / sourceHeight;
        }
      }
      if (videoWidth > 0 && videoHeight > 0) {
        control.setDisplaySize(videoWidth, videoHeight);
        control.setDisplayLocation(
            (canvasWidth - videoWidth) / 2, (canvasHeight - videoHeight) / 2);
      }
      control.setVisible(true);
    } catch (Throwable t) {
      fail(t.toString());
    }
  }

  private void startPlayer() {
    Player current;
    synchronized (this) {
      current = player;
      if (current == null || closed) {
        return;
      }
    }
    try {
      if (current.getState() != Player.STARTED) {
        current.start();
      }
    } catch (Exception e) {
      fail(e.toString());
    }
  }

  private void togglePause() {
    long time = pausedAt;
    if (time != NO_TIME) {
      resume();
    } else {
      pause();
    }
  }

  private void pause() {
    Player current;
    synchronized (this) {
      current = player;
      if (current == null || closed || pausedAt != NO_TIME) {
        return;
      }
      try {
        if (current.getState() == Player.STARTED) {
          pausedAt = current.getMediaTime();
          current.stop();
        }
      } catch (Exception e) {
      }
    }
    updatePauseCommands();
  }

  private void resume() {
    Player current;
    long time;
    synchronized (this) {
      current = player;
      time = pausedAt;
      if (current == null || closed || time == NO_TIME) {
        return;
      }
      pausedAt = NO_TIME;
      try {
        if (current.getState() != Player.STARTED) {
          if (time > 0) {
            current.setMediaTime(time);
          }
          current.start();
        }
      } catch (Exception e) {
        fail(e.toString());
      }
    }
    updatePauseCommands();
  }

  private void updatePauseCommands() {
    boolean paused;
    synchronized (this) {
      paused = pausedAt != NO_TIME;
    }
    if (paused) {
      removeCommand(pauseCommand);
      addCommand(resumeCommand);
    } else {
      removeCommand(resumeCommand);
      addCommand(pauseCommand);
    }
    repaint();
  }

  private void fail(final String message) {
    synchronized (this) {
      if (closed) {
        return;
      }
      closed = true;
    }
    Player current;
    synchronized (this) {
      current = player;
      player = null;
      videoControl = null;
    }
    Utils.closePlayerQuietly(current, this);
    navigator.callSerially(
        new Runnable() {
          public void run() {
            String detail = message == null || message.length() == 0 ? "" : "\n" + message;
            navigator.backAndShowAlert(Lang.tr("youtube.video_error") + detail, AlertType.ERROR);
          }
        });
  }

  private void closeAndBack() {
    Player current;
    synchronized (this) {
      if (closed) {
        return;
      }
      closed = true;
      current = player;
      player = null;
      videoControl = null;
    }
    Utils.closePlayerQuietly(current, this);
    navigator.back();
  }
}
