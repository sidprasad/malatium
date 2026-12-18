package org.alloytools.counterfactual;

import java.util.*;
import com.google.gson.*;
import java.io.*;
import edu.mit.csail.sdg.alloy4.*;
import edu.mit.csail.sdg.parser.*;
import edu.mit.csail.sdg.translator.*;

/** Sterling v1. Each tab starts from the original result. Search state travels
 * with each datum, so revisiting an old branch cannot modify its siblings. */
final class Provider {
    // The Sterling graph and script reducers both expect a parsed instance,
    // even for diagnostics. This empty envelope is never rendered as a model.
    private static final String EMPTY = """
        <alloy><instance bitwidth="4" maxseq="4" command="UNSAT">
          <sig label="univ" ID="2" builtin="yes"/>
          <sig label="Int" ID="1" parentID="2" builtin="yes"/>
          <sig label="seq/Int" ID="0" parentID="1" builtin="yes"/>
          <sig label="String" ID="3" parentID="2" builtin="yes"/>
        </instance></alloy>
        """;
    private final Result original;
    final NearMiss model;
    private final SolutionEnumerator enumeration;
    private final boolean temporal;
    private Map<String,Object> latest;
    // Keep XML rather than retaining a SAT solver and its native state per datum.
    private final Map<String,String> instances = new LinkedHashMap<>();
    private final CompModule world;
    private int counter = 1;
    private static final Gson JSON = new Gson();

    Provider(Result result) {
        this(result, null, false);
    }

    Provider(Result result, SolutionEnumerator enumeration, boolean temporal) {
        this.enumeration = enumeration;
        this.temporal = temporal;
        original = result;
        model = result.xml() != null ? null :
            new NearMiss(result.files(), result.options(), result.resolution(), result.index());
        world = model != null ? model.world : result.options() == null ? null : CompUtil.parseEverything_fromFile(
            A4Reporter.NOP, new LinkedHashMap<>(result.files()), result.options().originalFilename, result.resolution());
    }

    private Map<String,Object> datum(String id, String xml) {
        Map<String,Object> d = new LinkedHashMap<>();
        d.put("id", id);
        if (xml != null && world != null) {
            instances.put(id, xml);
            d.put("evaluator", true);
            if (instances.size() > 64) instances.remove(instances.keySet().iterator().next());
        }
        d.put("generatorName", original.command());
        d.put("format", "alloy");
        d.put("data", xml == null ? EMPTY : original.diagram(xml));
        d.put("buttons", actions());
        return d;
    }

    Map<String,Object> initial() {
        if (latest != null) return latest;
        var d = datum("1", original.xml());
        d.put("status", model == null ? "sat" : "unsat");
        if (model != null) {
            d.put("nearMissOptions", Map.of(
                "rules", model.rules.stream().map(NearMiss.Rule::formula).toList(),
                "fixed", model.fixed.stream().map(NearMiss.Rule::formula).toList()));
            d.put("core", original.core());
        }
        if (enumeration != null) latest = d;
        return d;
    }

    // These are the existing provider buttons used by both graph and table.
    // The operation codes are A4Solution.fork's native enumeration modes.
    private List<Map<String,String>> actions() {
        if (enumeration == null) return List.of();
        if (!temporal) return List.of(Map.of("text", "Next instance", "onClick", "next"));
        return List.of(Map.of("text", "Next trace", "onClick", "next"),
                       Map.of("text", "New configuration", "onClick", "configuration"),
                       Map.of("text", "New initial state", "onClick", "initial-state"),
                       Map.of("text", "Fork here", "onClick", "fork"));
    }

    private String enumerate(JsonObject click) {
        String action = click.get("onClick").getAsString();
        int mode = switch (action) {
            case "next" -> temporal ? -2 : -3;
            case "configuration" -> -1;
            case "initial-state" -> 0;
            case "fork" -> {
                if (!temporal || !click.has("context") || !click.getAsJsonObject("context").has("state"))
                    throw new IllegalArgumentException("Select a trace state to fork.");
                int state = click.getAsJsonObject("context").get("state").getAsBigDecimal().intValueExact();
                if (state < 0 || state == Integer.MAX_VALUE)
                    throw new IllegalArgumentException("Invalid trace state.");
                // Alloy's fork argument is the length of the prefix to keep.
                yield state + 1;
            }
            default -> throw new IllegalArgumentException("Unknown enumeration operation.");
        };
        if (enumeration == null || latest == null || (!temporal && mode != -3))
            throw new IllegalArgumentException("Enumeration unavailable.");
        String id = (String) latest.get("id");
        // An older tab or history item cannot fork the worker's linear iterator.
        if (click.has("id") && !id.equals(click.get("id").getAsString()))
            return message("data", Map.of("enter", List.of(latest)));
        try {
            String xml = enumeration.next(mode);
            if (xml == null)
                return note(id, action, temporal ? "No more results" : "No more instances",
                    "Alloy exhausted this search in the current scope.");
            var d = datum(String.valueOf(++counter), xml);
            d.put("status", "sat");
            latest = d;
            return message("data", Map.of("enter", List.of(d)));
        } catch (Exception e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            String note = Objects.toString(cause.getMessage(), "Could not enumerate instances.").split("\n")[0];
            return note(id, action, "Unable to continue · Retry", note);
        }
    }

    // The viewer displays diagnosticError only on counterfactuals. Keep the
    // last diagram visible and report the outcome on the requested action.
    private String note(String id, String action, String label, String note) {
        var buttons = actions().stream().map(b -> b.get("onClick").equals(action)
            ? Map.of("onClick", action, "text", label, "mouseover", note) : b).toList();
        latest.put("buttons", buttons);
        return message("data", Map.of("update", List.of(Map.of("id", id, "buttons", buttons, "diagnosticError", note))));
    }

    private List<Integer> indices(JsonArray list) {
        List<Integer> out = new ArrayList<>();
        for (var elem : list) {
            int i = elem.getAsBigDecimal().intValueExact();
            if (i < 0 || i >= model.rules.size()) throw new IllegalArgumentException("Unknown rule");
            out.add(i);
        }
        return out;
    }

    Map<String,Object> next(Set<Integer> keep, List<List<Integer>> previous) {
        var w = model.find(keep, previous);
        if (w == null) {
            var d = datum(String.valueOf(++counter), null);
            d.put("nearMiss", Map.of("originalId", "1", "reason", "fixed-unsat", "keep", keep));
            return d;
        }
        var ev = new Evidence(model, w.solution());
        var violations = w.dropped().stream().map(i -> ev.explain(model.rules.get(i))).toList();
        var history = new ArrayList<>(previous);
        history.add(w.dropped());
        // The XML can be exported independently from the CnD window.
        String xml = Result.xml(w.solution(), List.of()).replace(" command=\"", " command=\"Counterfactual for ");
        var d = datum(String.valueOf(++counter), xml);
        d.put("status", "counterfactual");
        d.put("nearMiss", Map.of("originalId", "1", "keep", keep, "previous", history,
            "more", w.more() ? "available" : "exhausted", "violations", violations));
        return d;
    }

    private String evaluate(String id, String expression, int state) {
        String xml = instances.get(id);
        if (xml == null) return "This instance is unavailable. Open the result again.";
        try {
            var sol = A4SolutionReader.read(world.getAllReachableSigs(), new XMLNode(new StringReader(xml)));
            for (var atom : sol.getAllAtoms()) world.addGlobal(atom.label, atom);
            for (var skolem : sol.getAllSkolems()) world.addGlobal(skolem.label, skolem);
            return String.valueOf(sol.eval(world.parseOneExpressionFromString(expression), state));
        } catch (IOException | RuntimeException e) {
            return e.toString();
        } finally {
            world.clearGlobals();
        }
    }

    private static String message(String type, Object payload) {
        return JSON.toJson(Map.of("type", type, "version", 1, "payload", payload));
    }

    synchronized String respond(String request) {
        JsonObject msg = JsonParser.parseString(request).getAsJsonObject();
        return switch (msg.get("type").getAsString()) {
            case "meta" -> {
                Map<String,Object> meta = new LinkedHashMap<>();
                meta.put("name", "Malatium");
                meta.put("features", List.of("embedded", "stateful-evaluation"));
                if (world != null) meta.put("evaluator", "alloy");
                meta.put("views", List.of("graph", "table"));
                meta.put("generators", List.of(original.command()));
                yield message("meta", meta);
            }
            case "data" -> message("data", Map.of("enter", List.of(initial())));
            case "eval" -> {
                var query = msg.getAsJsonObject("payload");
                String value = evaluate(query.get("datumId").getAsString(), query.get("expression").getAsString(),
                    query.has("state") ? query.get("state").getAsInt() : 0);
                if (temporal && !query.has("state")) value += " (state 0)";
                yield message("eval", Map.of("id", query.get("id").getAsString(), "result", value));
            }
            case "click" -> {
                var click = msg.getAsJsonObject("payload");
                if (enumeration != null) yield enumerate(click);
                if (model == null || !"near-miss".equals(click.get("onClick").getAsString()))
                    throw new IllegalArgumentException("Only near-miss requests are supported for an UNSAT result.");
                var ctx = click.getAsJsonObject("context");
                var keep = new LinkedHashSet<>(indices(ctx.getAsJsonArray("keep")));
                var previous = new ArrayList<List<Integer>>();
                for (var item : ctx.getAsJsonArray("previous")) previous.add(indices(item.getAsJsonArray()));
                yield message("data", Map.of("enter", List.of(next(keep, previous))));
            }
            default -> throw new IllegalArgumentException("Unknown Sterling message");
        };
    }
}
