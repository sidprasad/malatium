package org.alloytools.counterfactual;

import java.io.*;
import java.nio.file.*;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.*;
import com.google.gson.JsonParser;
import edu.mit.csail.sdg.alloy4.*;
import edu.mit.csail.sdg.alloy4whole.SimpleReporter;
import edu.mit.csail.sdg.translator.*;

/** Exercise the same solver process used by the GUI, including enumeration. */
public class ProviderTest {
    static final Path DIR = Path.of("build/fixtures/provider");

    static String execute(Path file, int command) throws Exception {
        var task = new SimpleReporter.SimpleTask1();
        task.options = new A4Options();
        task.options.originalFilename = file.toRealPath().toString();
        task.tempdir = DIR.toRealPath().toString();
        task.bundleIndex = command;
        task.bundleWarningNonFatal = true;
        task.resolutionMode = 1;
        task.map = new HashMap<>();
        var finish = new CompletableFuture<String>();
        WorkerEngine.run(task, A4Preferences.SubMemory.get(), A4Preferences.SubStack.get(), "",
            new WorkerEngine.WorkerCallback() {
                String xml;
                public void callback(Object m) {
                    if (m instanceof Throwable error) finish.completeExceptionally(error);
                    if (!(m instanceof Object[] event)) return;
                    if ("sat".equals(event[0])) xml = (String) event[3];
                    if ("metamodel".equals(event[0])) xml = (String) event[1];
                    if ("cnd".equals(event[0])) Bridge.registerResult(event);
                }
                public void done() { finish.complete(xml); }
                public void fail() { finish.completeExceptionally(new AssertionError("Solver failed")); }
            });
        return Objects.requireNonNull(finish.get(45, TimeUnit.SECONDS));
    }

    public static void main(String[] args) throws Exception {
        Files.createDirectories(DIR);
        var file = Files.writeString(DIR.resolve("next.als"), "sig A {} run { some A } for 2");
        try {
            String xml = execute(file, 0);
            var path = "/" + Bridge.attach(Bridge.xmlLink(xml)) + "/";
            String first = BridgeTest.post(path, "{\"type\":\"data\"}");
            var instance = JsonParser.parseString(first).getAsJsonObject().getAsJsonObject("payload")
                .getAsJsonArray("enter").get(0).getAsJsonObject();
            assert instance.get("evaluator").getAsBoolean();
            assert instance.getAsJsonArray("buttons").get(0).getAsJsonObject().get("onClick").getAsString().equals("next");
            String next = """
                {"type":"click","payload":{"onClick":"next","id":"1"}}
                """;
            String second = BridgeTest.post(path, next);
            assert second.contains("\"id\":\"2\"") && second.contains("A$") : second;
            assert BridgeTest.post(path, next).equals(second);
            String exhausted = BridgeTest.post(path, next.replace("\"1\"", "\"2\""));
            var payload = JsonParser.parseString(exhausted).getAsJsonObject().getAsJsonObject("payload");
            assert !payload.has("enter") && payload.has("update") : exhausted;
            assert payload.getAsJsonArray("update").get(0).getAsJsonObject().get("id").getAsString().equals("2");
            assert BridgeTest.post(path, """
                {"type":"eval","payload":{"id":"a","datumId":"2","expression":"some A"}}
                """).contains("\"true\"");
            var types = Files.writeString(DIR.resolve("types.als"), """
                abstract sig Base {}
                sig Left, Right extends Base {}
                sig Sub in Left + Right { rel: Right -> Left }
                run {}
                """);
            String typesXml = Result.fromXml(new File(execute(types, -2))).xml();
            assert typesXml.contains("label=\"extends\"") && typesXml.contains("label=\"in\"");
            assert typesXml.contains("label=\"rel\"><tuple><atom label=\"Sub\"/><atom label=\"Right\"/><atom label=\"Left\"/>")
                : typesXml;
            String meta = execute(Path.of("examples/placement.als"), -2);
            String diagram = Result.fromXml(new File(meta)).xml();
            assert diagram.contains("disks/Disk") && diagram.contains("disks/Replica") && diagram.contains("copies");
        } finally {
            WorkerEngine.stop();
        }
        var trace = Files.writeString(DIR.resolve("trace.als"),
            "one sig A { var link: set A } run { no link and after some link } for 1 but 2 steps");
        var live = Explore.run(trace.toString(),0);
        var p = new Provider(live, null, true);
        p.initial();
        String state0 = p.respond("""
            {"type":"eval","payload":{"id":"a","datumId":"1","expression":"some link","state":0}}
            """);
        assert state0.contains("\"false\"") : state0;
        String state1 = p.respond("""
            {"type":"eval","payload":{"id":"a","datumId":"1","expression":"some link","state":1}}
            """);
        assert state1.contains("\"true\"") : state1;

        // Alloy takes the number of states to keep, including the selected one.
        int[] prefix = {-1};
        var forking = new Provider(live, mode -> { prefix[0] = mode; return null; }, true);
        forking.initial();
        forking.respond("""
            {"type":"click","payload":{"id":"1","onClick":"fork","context":{"state":1}}}
            """);
        assert prefix[0] == 2 : prefix[0];

        var saved = Files.writeString(DIR.resolve("saved.xml"), live.xml().replace("</alloy>",
            "<source filename=\"private.als\" content=\"unrelated\"/><visualizer script=\"untrusted\"/></alloy>"));
        var imported = Result.fromXml(saved.toFile());
        assert !imported.xml().contains("private.als") && !imported.xml().contains("untrusted");
        assert imported.xml().split("<instance ").length == 3 : imported.xml();
        var data = new Provider(imported).initial();
        assert !data.containsKey("evaluator") && data.get("buttons").equals(List.of());
        try {
            Result.fromXml(Files.writeString(DIR.resolve("bad.xml"), "<alloy/>").toFile());
            throw new AssertionError("Empty document accepted");
        } catch (IOException expected) {}
        System.out.println("PASS  Analyzer enumeration, evaluation, traces, imported XML and metamodel");
    }
}
