/*
 * Compile-time JSR-135 video API stub. It is not packaged in the MIDlet.
 */
package javax.microedition.media.control;

import javax.microedition.media.Control;
import javax.microedition.media.MediaException;

/** Compile-time JSR-135 API stub. It is not packaged in the MIDlet. */
public interface VideoControl extends Control {
  int USE_DIRECT_VIDEO = 1;

  Object initDisplayMode(int mode, Object arg);

  void setDisplayFullScreen(boolean fullScreenMode) throws MediaException;

  void setDisplayLocation(int x, int y);

  void setDisplaySize(int width, int height) throws MediaException;

  void setVisible(boolean visible);

  int getDisplayWidth();

  int getDisplayHeight();

  int getSourceWidth();

  int getSourceHeight();

  byte[] getSnapshot(String imageType) throws MediaException;
}
