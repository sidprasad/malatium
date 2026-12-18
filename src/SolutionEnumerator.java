package org.alloytools.counterfactual;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import edu.mit.csail.sdg.alloy4.*;
import edu.mit.csail.sdg.alloy4whole.SimpleReporter.SimpleTask2;
import org.alloytools.alloy.core.AlloyCore;

/** Continue the original solver's enumeration, including Alloy's symmetry
 * breaking and temporal forks. The HTTP request waits off the Swing thread. */
@FunctionalInterface
interface SolutionEnumerator {
    String next(int mode) throws Exception;

    static SolutionEnumerator worker(String filename) {
        return mode -> {
            if (WorkerEngine.isBusy()) throw new IOException("Wait for Alloy to finish solving.");
            var task = new SimpleTask2();
            task.filename = filename;
            task.index = mode;
            var reply = new CompletableFuture<String>();
            var callback = new WorkerEngine.WorkerCallback() {
                String xml;
                String error;
                boolean exhausted;
                public void callback(Object message) {
                    if (message instanceof Throwable e) error = e.getMessage();
                    if (!(message instanceof Object[] msg)) return;
                    if ("declare".equals(msg[0])) xml = (String) msg[2];
                    if ("exhausted".equals(msg[0])) exhausted = true;
                    if ("pop".equals(msg[0])) error = ((String) msg[1]).strip();
                }
                public void done() {
                    if (error != null) reply.completeExceptionally(new IOException(error));
                    else if (xml == null && !exhausted) reply.completeExceptionally(new IOException("Missing solver response."));
                    else reply.complete(xml);
                }
                public void fail() {
                    reply.completeExceptionally(new IOException(error == null ? "Alloy stopped solving." : error));
                }
            };
            if (AlloyCore.isDebug()) WorkerEngine.runLocally(task, callback);
            else WorkerEngine.run(task, A4Preferences.SubMemory.get(), A4Preferences.SubStack.get(), "", callback);
            return reply.get();
        };
    }
}
