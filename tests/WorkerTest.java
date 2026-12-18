package org.alloytools.counterfactual;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import edu.mit.csail.sdg.alloy4.*;
import edu.mit.csail.sdg.alloy4whole.SimpleReporter;
import edu.mit.csail.sdg.translator.*;

/** Exercise Alloy's actual worker and callback serialization without a display. */
public class WorkerTest {
    static final List<Result> results = new ArrayList<>();
    static final List<String> events = new ArrayList<>();
    public static void main(String[] args) throws Exception {
        var task = new SimpleReporter.SimpleTask1();
        task.options = new A4Options();
        String model = Path.of("examples/placement.als").toRealPath().toString();
        task.options.originalFilename = model;
        task.tempdir = Files.createTempDirectory("alloy-worker-").toString();
        task.bundleIndex = -1;
        task.bundleWarningNonFatal = true;
        task.resolutionMode = 1;
        task.map = new HashMap<>();
        task.map.put(model, Files.readString(Path.of(model)).replace("placement:", "unsaved:"));
        String disks = Path.of("examples/disks.als").toRealPath().toString();
        task.map.put(disks, Files.readString(Path.of(disks)).replace("lone copies", "one copies"));
        task.run(new WorkerEngine.WorkerCallback() {
            public void callback(Object message) {
                if (!(message instanceof Object[] msg)) return;
                events.add((String)msg[0]);
                if (msg[0].equals("cnd")) {
                    try {
                        var bytes = new ByteArrayOutputStream();
                        new ObjectOutputStream(bytes).writeObject(msg);
                        Object[] copy = (Object[])new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())).readObject();
                        results.add((Result)copy[1]);
                    } catch (Exception e) { throw new AssertionError(e); }
                } else if (msg[0].equals("") && msg[1].toString().contains("Could not prepare"))
                    throw new AssertionError(msg[1]);
            }
            public void done() {}
            public void fail() { throw new AssertionError("worker failed"); }
        });
        assert results.size()==2 : events;
        var p = new Provider(results.get(0));
        assert p.model.command.label.equals("unsaved");
        assert p.model.rules.size()==3;
        assert p.model.rules.get(2).formula().text().equals("one copies");
        assert p.model.find(Set.of(), List.of()).dropped().equals(List.of(2));
        assert results.get(1).xml().contains("Replica$0");
        assert new Provider(results.get(1)).initial().get("format").equals("alloy");
        assert events.indexOf("unsat") < events.indexOf("cnd") && events.indexOf("sat") < events.lastIndexOf("cnd");
        edu.mit.csail.sdg.alloy4whole.PanelTest.check(results.get(0), results.get(1));
        org.alloytools.alloy.lsp.provider.LanguageServerTest.check(results.get(0), results.get(1));
        System.out.println("PASS  real Analyzer worker, SAT/UNSAT callbacks, snapshot, serialization");
    }
}
