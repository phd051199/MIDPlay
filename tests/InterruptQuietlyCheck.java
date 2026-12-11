package midplay.util;

/**
 * Desktop check for thread interruption on BlackBerry (#44). Not part of the MIDlet.
 * Run after ./build.sh, with any JDK 8+:
 *
 *   mkdir -p build/check
 *   javac -cp build/standalone/compiled:lib/midp_2.0.jar -d build/check tests/InterruptQuietlyCheck.java
 *   java -cp build/check:build/standalone/compiled:lib/midp_2.0.jar midplay.util.InterruptQuietlyCheck
 */
public class InterruptQuietlyCheck {

  /** Behaves like BlackBerry's Thread: interrupt() throws IllegalThreadStateException. */
  private static class BbThread extends Thread {
    int interrupts;

    public void interrupt() {
      interrupts++;
      throw new IllegalThreadStateException();
    }
  }

  public static void main(String[] args) throws Exception {
    Utils.interruptQuietly(null);

    // Finished update-check thread: stop() of the next search must not touch it.
    BbThread finished = new BbThread();
    finished.start();
    finished.join();
    Utils.interruptQuietly(finished);
    if (finished.interrupts != 0) {
      throw new RuntimeException("a finished thread must not be interrupted");
    }

    // Still running but the VM refuses to interrupt it: must not escape.
    BbThread alive = new BbThread();
    alive.setDaemon(true);
    alive.start();
    Utils.interruptQuietly(alive);
    if (alive.interrupts != 1) {
      throw new RuntimeException("a running thread must still be interrupted");
    }

    // A normal JVM: the interrupt is delivered.
    Thread waiting =
        new Thread(
            new Runnable() {
              public void run() {
                synchronized (this) {
                  try {
                    wait();
                  } catch (InterruptedException e) {
                  }
                }
              }
            });
    waiting.setDaemon(true);
    waiting.start();
    Utils.interruptQuietly(waiting);
    waiting.join(5000);
    if (waiting.isAlive()) {
      throw new RuntimeException("a live thread was not interrupted");
    }

    System.out.println("InterruptQuietlyCheck OK");
  }
}
