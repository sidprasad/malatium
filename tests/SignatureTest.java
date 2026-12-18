package org.alloytools.counterfactual;

import java.nio.file.*;
import java.util.*;
import edu.mit.csail.sdg.ast.*;
import edu.mit.csail.sdg.translator.*;
import static org.alloytools.counterfactual.SearchTest.compare;

public class SignatureTest {
    private static final Path DIR = Path.of("build/fixtures").toAbsolutePath();

    private static Result run(String name, String text) throws Exception {
        Path file = DIR.resolve(name + ".als");
        Files.writeString(file, text);
        return Explore.run(file.toString(), 0);
    }

    // Ask the ordinary Analyzer to parse each edited model from scratch. This
    // oracle is independent of how the diagnostic parser lifts signature facts.
    private static void differential(String name, String decl, String[] clauses, String cmd) throws Exception {
        NearMiss model = null;
        for (int mask = 0; mask < (1 << clauses.length); mask++) {
            StringBuilder source = new StringBuilder(decl + " {\n");
            for (int i = 0; i < clauses.length; i++)
                if ((mask & (1 << i)) == 0) source.append(clauses[i]).append("\n");
            Result original = run(name, source + "}\n" + cmd);
            if (mask == 0) {
                assert original.xml() == null;
                model = new Provider(original).model;
                assert model.rules.size() == clauses.length : model.rules;
                for (int i = 0; i < clauses.length; i++) {
                    var f = model.rules.get(i).formula();
                    assert f.text().equals(clauses[i]) : f;
                    assert f.line().equals(i+2) : f;
                }
            }
            Expr formula = ExprConstant.TRUE;
            for (int i = 0; i < clauses.length; i++)
                if ((mask & (1 << i)) == 0) formula = formula.and(model.rules.get(i).expr());
            assert model.solve(formula).satisfiable() == (original.xml() != null) : name + " mask " + mask;
        }
    }

    public static void main(String[] args) throws Exception {
        Files.createDirectories(DIR);
        String simple = "sig N { link: set N } { some link and no link } ";
        compare(run("conflict", simple + "run {} for exactly 1 N"), 2, 2);
        compare(run("empty", simple + "run { some N } for 2"), 3, 3);
        compare(run("decl", "sig N { link: one N } { no link } run {} for exactly 1 N"), 1, 1);
        compare(run("inherited", "abstract sig A {} { no this } one sig B extends A {} run {}"), 1, 1);
        compare(run("shared", "sig A, B {} { no this } run {} for exactly 1 A, exactly 1 B"), 2, 1);
        compare(run("ordered", "open util/ordering[A]\nsig A {} { no this } run {} for exactly 2 A"), 1, 1);
        compare(run("checkSig", "sig A { f: set A } { no f } assert p { no f } check p for 2"), 1, 1);
        compare(run("implication", "sig A { f: set A } { no f } assert p { some A implies no f } check p for 2"), 2, 1);
        differential("split", "sig N { link: set N }",
            new String[]{"some link", "lone link", "no link"}, "run {} for exactly 2 N");
        differential("singletonFacts", "one sig N { link: set N }",
            new String[]{"this in link", "no link"}, "run {} for 2");
        differential("nestedFacts", "sig N { link: set N }",
            new String[]{"some link or this in link", "no link", "all x: N | x in link and this in x.@link"},
            "run {} for exactly 2 N");
        differential("acyclic", "sig N { link: lone N }",
            new String[]{"some link", "this not in this.^@link"}, "run {} for exactly 2 N");
        differential("calls", "pred yes[n: set N] { some n } sig N { link: set N }",
            new String[]{"yes[link]", "not yes[link]"}, "run {} for exactly 1 N");
        var nested = new Provider(run("inner", "sig N { link: one N } { all x: link | no x.@link } "
            + "run {} for exactly 2 N")).model;
        var sample = nested.find(Set.of(), List.of());
        var cases = new Evidence(nested, sample.solution()).explain(nested.rules.get(0)).cases();
        assert cases.size() == 2 : cases;
        for (var item : cases) {
            assert item.bindings().get(0).variable().equals("this");
            assert item.bindings().get(1).variable().equals("x");
            var edge = (List<?>) ((List<?>)item.evaluations().get(0).get("tuples")).get(0);
            assert edge.get(0).equals(item.bindings().get(1).atom()) : item;
        }
        var literal = new Provider(run("strSig", "one sig N {} { no String some \"x\" } run {}")).model;
        var w = literal.find(Set.of(), List.of());
        assert w.dropped().equals(List.of(0)) && !w.more() : w;

        Result imported = Explore.run("examples/placement.als", 0);
        compare(imported, 3, 2);
        var provider = new Provider(imported);
        NearMiss m = provider.model;
        var first = m.find(Set.of(), List.of());
        assert first.dropped().equals(List.of(2)) && first.more();
        var v = new Evidence(m, first.solution()).explain(m.rules.get(2));
        assert v.formula().signature().equals("disks/Disk");
        assert v.formula().text().equals("lone copies") && v.formula().line().equals(9);
        assert v.formula().file().toString().endsWith("disks.als");
        var c = v.cases().get(0);
        var binding = c.bindings().get(0);
        assert binding.variable().equals("this") && binding.atom().contains("Disk$");
        var value = c.evaluations().get(0);
        assert value.get("relation").equals("copies");
        var tuples = (List<?>) value.get("tuples");
        assert tuples.size() >= 2;
        for (Object tuple : tuples) assert ((List<?>) tuple).get(0).equals(binding.atom());
        var instance = provider.next(Set.of(), List.of());
        assert SearchTest.eval(provider, instance.get("id").toString(), "allStored").equals("true");
        assert SearchTest.eval(provider, instance.get("id").toString(), "all d: Disk | lone d.copies").equals("false");
        assert Explore.run("examples/placement.als", 1).xml() != null;

        // The captured source, including imported files, survives later edits.
        Files.writeString(DIR.resolve("sub.als"), "module sub\nsig S {} {no this}");
        var snapshot = run("usesSub", "open sub\nrun {} for exactly 1 S");
        Files.writeString(DIR.resolve("sub.als"), "module sub\nsig S {}");
        compare(snapshot, 1, 1);
        Files.writeString(DIR.resolve("parameterized.als"),
            "module parameterized[T]\nsig Part { xs: set T } { some xs no xs }");
        var modules = run("twoUses", """
            open parameterized[A] as left
            open parameterized[B] as right
            one sig A, B {}
            run {} for exactly 1 left/Part, exactly 1 right/Part
            """);
        compare(modules, 4, 4);
        var labels = new Provider(modules).model.rules.stream()
            .map(rule -> rule.formula().signature()).toList();
        assert labels.equals(List.of("left/Part", "left/Part", "right/Part", "right/Part")) : labels;

        // Exercise conflicting prefixes both inside a batch and at its boundary.
        for (int index : List.of(0, 1, 3, 13, 31, 63)) {
            var many = new Provider(run("many", "one sig N {} { " + "some this\n".repeat(index)
                + "no this\n" + "some this\n".repeat(63 - index) + "} run {}")).model;
            var only = many.find(Set.of(), List.of());
            assert only.dropped().equals(List.of(index)) && !only.more();
            assert many.find(Set.of(index), List.of()) == null;
        }
        System.out.println("PASS  per-clause signature facts, fresh Alloy parses, imports, check goals and evidence");
    }
}
