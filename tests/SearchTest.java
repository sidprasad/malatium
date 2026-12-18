package org.alloytools.counterfactual;

import java.nio.file.*;
import java.util.*;
import edu.mit.csail.sdg.ast.*;
import edu.mit.csail.sdg.translator.*;
import com.google.gson.*;

public class SearchTest {
    private static final Path DIR = Path.of("build/fixtures").toAbsolutePath();
    private static Result run(String file, String model) throws Exception {
        Path p = DIR.resolve(file + ".als");
        Files.writeString(p, model);
        return Explore.run(p.toString(), 0);
    }

    // Independent oracle: test every subset of these small examples against
    // Alloy, then check that exactly the minimal corrections are enumerated.
    static void compare(Result result, int n, int expected) {
        var m = new Provider(result).model;
        assert m.rules.size() == n : m.rules;
        assert !m.solve(m.command.formula).satisfiable();
        var oracle = new HashSet<Set<Integer>>();
        for (int mask = 0; mask < (1<<n); mask++) {
            Set<Integer> removed = new HashSet<>();
            Expr e = ExprConstant.TRUE;
            for (var r : m.fixed) e = e.and(r.expr());
            for (int i=0; i<n; i++) {
                if ((mask & (1<<i)) != 0) removed.add(i);
                else e = e.and(m.rules.get(i).expr());
            }
            if (!m.solve(e).satisfiable()) continue;
            boolean minimal = true;
            for (int i : removed) {
                if (m.solve(e.and(m.rules.get(i).expr())).satisfiable()) minimal = false;
            }
            if (minimal) oracle.add(removed);
        }
        assert oracle.size() == expected : oracle;
        for (int pinned = -1; pinned < n; pinned++) {
            var corrections = new HashSet<>(oracle);
            var pins = pinned < 0 ? Set.<Integer>of() : Set.of(pinned);
            corrections.removeIf(d -> !Collections.disjoint(d, pins));
            var history = new ArrayList<List<Integer>>();
            while (!corrections.isEmpty()) {
                var w = m.find(pins, history);
                assert w != null;
                assert corrections.remove(Set.copyOf(w.dropped())) : w;
                assert w.more() == !corrections.isEmpty();
                for (int i=0;i<n;i++) {
                    assert w.solution().eval(m.rules.get(i).expr()).equals(!w.dropped().contains(i));
                }
                for (var r : m.fixed) assert Boolean.TRUE.equals(w.solution().eval(r.expr()));
                history.add(w.dropped());
            }
            assert m.find(pins, history) == null;
        }
        System.out.println("PASS  " + result.command() + "   " + oracle);
    }
    static String eval(Provider p, String id, String expression) {
        String request = new Gson().toJson(Map.of("type","eval","payload", Map.of("id","demo",
            "datumId",id,"expression",expression)));
        return JsonParser.parseString(p.respond(request)).getAsJsonObject()
            .getAsJsonObject("payload").get("result").getAsString();
    }
    public static void main(String[] args) throws Exception {
        Files.createDirectories(DIR);
        var storage = Explore.run("examples/storage.als", 0);
        compare(storage, 2, 2);
        var provider = new Provider(storage);
        var one = provider.next(Set.of(0), List.of());
        var two = provider.next(Set.of(1), List.of());
        String a = eval(provider, one.get("id").toString(), "allStored");
        String b = eval(provider, two.get("id").toString(), "allStored");
        assert a.equals("true") && b.equals("false") : a + "/" + b;
        assert eval(provider, "2", "separated").equals("false");
        assert eval(provider, "2", "Replica$0 in Replica").equals("true");
        var feasible = new Provider(Explore.run("examples/storage.als", 1));
        feasible.initial();
        assert eval(feasible, "1", "separated and allStored").equals("true");
        var m = new Provider(storage).model;
        assert m.find(Set.of(0,1),List.of()) == null;
        var first = m.find(Set.of(),List.of());
        assert first.dropped().equals(List.of(1));
        var v = new Evidence(m,first.solution()).explain(m.rules.get(1));
        assert v.formula().predicate().equals("separated") && v.formula().line().equals(7);
        var ex = v.cases().get(0);
        assert ex.bindings().get(0).variable().equals("d");
        var eval = ex.evaluations().get(0);
        assert eval.get("relation").equals("copies");
        assert ((List<?>)eval.get("tuples")).size() >= 2;
        var second = m.find(Set.of(1),List.of());
        var v2 = new Evidence(m,second.solution()).explain(m.rules.get(0));
        assert v2.cases().get(0).evaluations().get(0).get("value").equals(List.of());
        compare(Explore.run("examples/check.als",0),1,1);
        compare(Explore.run("examples/check.als",1),2,1);
        compare(run("independent","sig A,B {} run { some A and no A and some B and no B } for 2"),4,4);
        compare(run("sizes","sig A,B {} run { some (A -> B) and no A and no B } for 2"),3,2);
        compare(run("nested","sig A {} pred p { some A and no A } pred q { p } run q for 3"),2,2);
        compare(run("singleton","one sig A {} { no this } run { some A } for 2"),2,1);
        compare(run("fixed","one sig A { f: one B } sig B {} run {} for exactly 0 B"),0,0);
        compare(run("nofacts","sig A {} assert reflexive { A = A } check reflexive for 2"),0,0);
        compare(run("negated","sig A {} fact { some A } assert a { not no A } check a for 2"),1,1);
        Files.writeString(DIR.resolve("base.als"),"module base\nsig A {} fact { some A }");
        compare(run("consumer","open base\nrun { no A } for 2"),1,1);
        var strings = new Provider(run("literals","sig A {} run { no String and some \"ok\" } for 2")).model;
        var w = strings.find(Set.of(),List.of());
        assert w.dropped().equals(List.of(0)) && !w.more() : w;
        assert strings.find(Set.of(0), List.of()) == null;
        Files.writeString(DIR.resolve("side.cnd"),"directives:\n  - flag: hideDisconnectedBuiltIns\n# <&\"");
        var sat = new Provider(run("side","one sig A {} run {}")).initial();
        assert !sat.containsKey("nearMissOptions");
        assert sat.get("data").toString().contains("&lt;&amp;&quot;");
        try {
            run("time","var sig A {} run { always some A and always no A }");
            throw new AssertionError("Temporal model was accepted");
        } catch (IllegalArgumentException expected) { assert expected.getMessage().contains("static"); }
        System.out.println("PASS  evidence, literal bounds, SAT sidecar, temporal guard");
    }
}
