package org.alloytools.counterfactual;

import java.util.*;
import edu.mit.csail.sdg.alloy4.*;
import edu.mit.csail.sdg.ast.*;
import edu.mit.csail.sdg.parser.*;
import edu.mit.csail.sdg.translator.*;

/** One parsed command, including its original source snapshot. Only positive
 * top-level conjuncts are eligible. Never split an arbitrary Boolean formula. */
final class NearMiss {
    record Formula(String text, Object predicate, Object file, Object line, String signature) {}
    record Rule(Expr expr, Formula formula) {}
    record Witness(List<Integer> dropped, A4Solution solution, boolean more) {}

    final CompModule world;
    final Command command;
    final A4Options options;
    final Map<String,String> source;
    final List<Rule> rules = new ArrayList<>();
    final List<Rule> fixed = new ArrayList<>();
    private Expr background = ExprConstant.TRUE;

    // Only the diagnostic parse uses this hook. Normally the translator enforces
    // every Sig.getFacts() entry, even after changing the command formula.
    private static final class SignatureFacts extends A4Reporter implements CompModule.SignatureFactHandler {
        final Map<Sig,Expr> bodies = new LinkedHashMap<>();

        @Override public boolean takeSignatureFact(Sig sig, Expr body) {
            String file = sig.pos.filename;
            if (file.isEmpty() || file.startsWith(Util.jarPrefix())) return false;
            bodies.put(sig, body);
            return true;
        }
    }

    NearMiss(Map<String,String> files, A4Options original, int resolution, int index) throws Err {
        options = new A4Options(); // portable SAT4J for the diagnostic solves
        options.originalFilename = original.originalFilename;
        options.noOverflow = original.noOverflow;
        options.unrolls = original.unrolls;
        options.skolemDepth = original.skolemDepth;
        options.symmetry = original.symmetry;
        source = new LinkedHashMap<>(files);
        var signatures = new SignatureFacts();
        world = CompUtil.parseEverything_fromFile(signatures, source, options.originalFilename, resolution);
        Command parsed = world.getAllCommands().get(index);
        if (!Result.eligible(parsed, world.getAllReachableSigs()))
            throw new IllegalArgumentException("Choose a static command with a single scope.");

        // Alloy 6.2 resolves a check as globalFacts AND NOT(assertion).
        // The last conjunct is the negation added by CompModule.resolveCommand.
        List<Expr> parts = new ArrayList<>();
        conjuncts(parsed.formula, parts);
        if (parsed.check) {
            Expr last = parts.remove(parts.size() - 1).deNOP();
            if (!(last instanceof ExprUnary n && n.op == ExprUnary.Op.NOT))
                throw new IllegalArgumentException("Could not isolate the negated assertion safely.");
            Expr assertion = n.sub.deNOP();
            if (assertion instanceof ExprBinary b && b.op == ExprBinary.Op.IMPLIES) {
                conjuncts(b.left, parts);
                requireNegation(b.right);
            } else requireNegation(n.sub);
        }
        for (Expr part : parts) add(part, null, new HashSet<>());

        // all this: S | (P and Q) is equivalent to the conjunction of two
        // universals. Reuse Alloy's resolved binder, including implicit field
        // joins. An empty S still satisfies both. Keep each original source span.
        Expr full = parsed.formula;
        for (var entry : signatures.bodies.entrySet()) {
            Sig sig = entry.getKey();
            List<Expr> clauses = new ArrayList<>();
            conjuncts(entry.getValue(), clauses);
            for (Expr clause : clauses) {
                if (clause.deNOP() == ExprConstant.TRUE) continue;
                Expr quantified = clause.forAll(sig.decl);
                Formula f = formula(clause, null);
                rules.add(new Rule(quantified, new Formula(f.text, false, f.file, f.line,
                    sig.label.replaceFirst("^this/", ""))));
                full = full.and(quantified);
            }
        }
        command = parsed.change(full);

        // ScopeComputer derives String atoms from the command syntax. A dropped
        // formula must not accidentally remove the only occurrence of a literal.
        for (String literal : command.getAllStringConstants(world.getAllReachableSigs())) {
            Expr str = ExprConstant.Op.STRING.make(Pos.UNKNOWN, literal);
            background = background.and(str.equal(str));
        }
        for (Rule r : fixed) background = background.and(r.expr);
    }

    private static void conjuncts(Expr e, List<Expr> out) {
        Expr x = e.deNOP();
        if (x instanceof ExprList l && l.op == ExprList.Op.AND) {
            for (Expr a : l.args) conjuncts(a, out);
        } else if (x instanceof ExprBinary b && b.op == ExprBinary.Op.AND) {
            conjuncts(b.left, out);
            conjuncts(b.right, out);
        } else out.add(e);
    }

    private void requireNegation(Expr goal) {
        Formula f = formula(goal, null);
        fixed.add(new Rule(goal.not(), new Formula("not (" + f.text + ")", false, f.file, f.line, null)));
    }

    private void add(Expr e, String predicate, Set<Func> expanding) {
        Expr x = e.deNOP();
        if (x == ExprConstant.TRUE) return;
        // Imported top-level facts stay in force. A call from the
        // main module to an imported predicate is one local requirement.
        if (e.span().filename.startsWith(Util.jarPrefix()) ||
            (!e.span().filename.isEmpty() && !e.span().filename.equals(options.originalFilename))) {
            fixed.add(new Rule(e, formula(e, predicate)));
            return;
        }
        if (x instanceof ExprCall call && call.fun.isPred && call.args.isEmpty()
            && call.fun.pos.filename.equals(options.originalFilename) && expanding.add(call.fun)) {
            List<Expr> body = new ArrayList<>();
            conjuncts(call.fun.getBody(), body);
            for (Expr p : body) add(p, call.fun.label.replaceFirst("^this/", ""), expanding);
            expanding.remove(call.fun);
        } else rules.add(new Rule(e, formula(e, predicate)));
    }

    String text(Expr e) {
        Pos p = e.span();
        String s = source.get(p.filename);
        String t = s == null ? null : p.substring(s);
        if (t == null || t.isBlank()) return e.toString().replace("this/", "");
        return t.strip();
    }

    Formula formula(Expr e, String predicate) {
        Expr x = e.deNOP();
        // A reference wraps the declaration in NOOP. Its span points to the use.
        Expr display = x instanceof Sig || x instanceof ExprVar || x instanceof Sig.Field ? e : x;
        Pos p = display.span();
        return new Formula(text(display), predicate == null ? false : predicate,
            p.filename.isEmpty() ? false : p.filename, p.y > 0 ? p.y : false, null);
    }

    A4Solution solve(Expr formula) throws Err {
        return TranslateAlloyToKodkod.execute_command(A4Reporter.NOP,
            world.getAllReachableSigs(), command.change(formula), options);
    }

    private Expr block(List<Integer> dropped) {
        if (dropped.isEmpty()) throw new IllegalArgumentException("Empty correction");
        Expr result = ExprConstant.FALSE;
        for (int i : dropped) result = result.or(rules.get(i).expr);
        return result;
    }

    /** Grow a maximal satisfiable subset in source order. A previous correction
     * D is excluded by requiring at least one formula from D. Such blockers are
     * monotone in the retained formulas, so maximality holds without them too. */
    Witness find(Set<Integer> keep, List<List<Integer>> previous) throws Err {
        Expr retained = background;
        for (int i : keep) retained = retained.and(rules.get(i).expr);
        for (List<Integer> d : previous) retained = retained.and(block(d));
        A4Solution witness = solve(retained);
        if (!witness.satisfiable()) return null;
        List<Integer> pending = new ArrayList<>(), dropped = new ArrayList<>();
        for (int i = 0; i < rules.size(); i++) if (!keep.contains(i)) pending.add(i);
        Expr base = retained;
        // A satisfiable batch has satisfiable prefixes. Grow batches until a
        // conflict, then binary-search for the first rule that would fail the
        // original one-at-a-time greedy search. failedEnd is exclusive.
        int batch = 1, failedEnd = -1;
        for (int start = 0; start < pending.size();) {
            if (failedEnd == start + 1) {
                dropped.add(pending.get(start++));
                failedEnd = -1;
                batch = 1;
                continue;
            }
            int count = failedEnd < 0 ? Math.min(batch, pending.size() - start) : (failedEnd - start) / 2;
            List<Expr> candidate = new ArrayList<>();
            candidate.add(retained);
            for (int j = start; j < start + count; j++) candidate.add(rules.get(pending.get(j)).expr);
            Expr conjunction = ExprList.make(null, null, ExprList.Op.AND, candidate);
            A4Solution trial = solve(conjunction);
            if (trial.satisfiable()) {
                retained = conjunction;
                witness = trial;
                start += count;
                batch = count * 2;
            } else {
                failedEnd = start + count;
            }
        }
        if (dropped.isEmpty()) throw new IllegalStateException("The original command is satisfiable.");
        // Look ahead with only the fixed rules, pins and blockers. Never
        // require the last witness's entire retained set when seeking another.
        boolean more = solve(base.and(block(dropped))).satisfiable();
        return new Witness(List.copyOf(dropped), witness, more);
    }
}
