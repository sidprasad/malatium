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
    // Keep XML rather than retaining a SAT solver and its native state per datum.
    private final Map<String,String> instances = new LinkedHashMap<>();
    private final CompModule world;
    private int counter = 1;
    private static final Gson JSON = new Gson();

    Provider(Result result) {
        original = result;
        model = result.xml() != null ? null :
            new NearMiss(result.files(), result.options(), result.resolution(), result.index());
        world = model != null ? model.world : CompUtil.parseEverything_fromFile(
            A4Reporter.NOP, new LinkedHashMap<>(result.files()), result.options().originalFilename, result.resolution());
    }

    private Map<String,Object> datum(String id, String xml) {
        Map<String,Object> d = new LinkedHashMap<>();
        d.put("id", id);
        if (xml != null) {
            instances.put(id, xml);
            d.put("evaluator", true);
            if (instances.size() > 64) instances.remove(instances.keySet().iterator().next());
        }
        d.put("generatorName", original.command());
        d.put("format", "alloy");
        d.put("data", xml == null ? EMPTY : original.diagram(xml));
        d.put("buttons", List.of());
        return d;
    }

    Map<String,Object> initial() {
        var d = datum("1", original.xml());
        d.put("status", model == null ? "sat" : "unsat");
        if (model != null) {
            d.put("nearMissOptions", Map.of(
                "rules", model.rules.stream().map(NearMiss.Rule::formula).toList(),
                "fixed", model.fixed.stream().map(NearMiss.Rule::formula).toList()));
            d.put("core", original.core());
        }
        return d;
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
            d.put("nearMiss", Map.of("originalId", "1", "reason", "fixed-unsat"));
            return d;
        }
        var ev = new Evidence(model, w.solution());
        var violations = w.dropped().stream().map(i -> ev.explain(model.rules.get(i))).toList();
        var history = new ArrayList<>(previous);
        history.add(w.dropped());
        // The XML can be exported independently from the CnD window.
        String xml = Result.xml(w.solution()).replace(" command=\"", " command=\"Counterfactual for ");
        var d = datum(String.valueOf(++counter), xml);
        d.put("status", "counterfactual");
        d.put("nearMiss", Map.of("originalId", "1", "keep", keep, "previous", history,
            "more", w.more() ? "available" : "exhausted", "violations", violations));
        return d;
    }

    private String evaluate(String id, String expression) {
        String xml = instances.get(id);
        if (xml == null) return "This instance is unavailable. Open the result again.";
        try {
            var sol = A4SolutionReader.read(world.getAllReachableSigs(), new XMLNode(new StringReader(xml)));
            for (var atom : sol.getAllAtoms()) world.addGlobal(atom.label, atom);
            for (var skolem : sol.getAllSkolems()) world.addGlobal(skolem.label, skolem);
            return String.valueOf(sol.eval(world.parseOneExpressionFromString(expression)));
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
            case "meta" -> message("meta", Map.of("name", "Malatium", "evaluator", "alloy",
                "views", List.of("graph", "table"), "generators", List.of(original.command())));
            case "data" -> message("data", Map.of("enter", List.of(initial())));
            case "eval" -> {
                var query = msg.getAsJsonObject("payload");
                String value = evaluate(query.get("datumId").getAsString(), query.get("expression").getAsString());
                yield message("eval", Map.of("id", query.get("id").getAsString(), "result", value));
            }
            case "click" -> {
                var click = msg.getAsJsonObject("payload");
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
