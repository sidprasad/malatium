# Malatium

**Alloy, but you can see what almost worked.**

Malatium is an experimental build of Alloy Analyzer 6.2.0. When a command
is UNSAT, it finds an instance that would become possible if a minimal set
of constraints were relaxed. [Cope and Drag](https://github.com/sidprasad/copeanddrag)
shows that instance alongside the violated constraints and highlights the
atoms and tuples involved. The original command remains UNSAT.

## Try it

Download the Malatium artifact from a successful [build](https://github.com/sidprasad/malatium/actions/workflows/build.yml)
and unpack the included ZIP. Open `dist/storage-demo.html` in a browser for an
offline replay. The demo uses actual solver results for all pin choices in the
example. To analyze your own models or evaluate expressions, use the JAR with
Java 17 or newer.

On macOS, open `Launch-Alloy.command`. From a terminal on any platform, run

```sh
java -jar dist/Malatium.jar gui examples/placement.als
```

1. Execute **Run placement**. Three replicas must fit on two disks.
2. Click **Explore counterfactuals in Cope and Drag**. Leave the Analyzer open.
3. Click **Find a counterfactual**. One disk holds two replicas. Its two edges
   are highlighted, and the panel identifies the violated clause, `lone copies`,
   in the imported [disks.als](examples/disks.als) module.
4. Click **Find another counterfactual**. The capacity rule holds, but one
   replica is missing from storage. Try `allStored` in the evaluator.
5. Use **Back to rule selection** and check the rules that must hold.
   Keeping both `allStored` and `lone copies` makes a near miss impossible.

The **feasible** command gives an ordinary instance. Choose **View in Cope
and Drag** to see it. The standard Alloy viewer and core links remain
available. Place a matching `.cnd` layout file next to the main model to
customize the diagram. Re-execute the command to pick up changes.

## Signature facts

Consider the two constraints on each disk.

```alloy
sig Disk {
  copies: set Replica
} {
  some copies
  lone copies
}
```

Malatium can relax `lone copies` while retaining `some copies`. Each clause
is a separate rule, even when the signature comes from another user module.
The panel shows the signature, source file, line and a binding for `this`.
For nested universal quantifiers, it can show the inner bindings too.
Separate instantiations of a parameterized module have independent rules,
identified by their module aliases.
With more than five rules, you can filter the list by file, signature,
predicate or expression. Filtering leaves all pin choices in effect.

The Analyzer executes the original model as usual. On a separate parse of
the captured source, including unsaved buffers, Malatium collects the
typechecked signature facts before Alloy makes them implicit in every solve.
It splits positive top-level conjunctions and quantifies each clause over
the original signature. This preserves implicit field joins and vacuous
truth for empty signatures. Relaxing a clause permits violations on any
number of atoms. It does not remove the signature or change its fields.

## What can change

- The scope, bitwidth, signature and field declarations, multiplicities,
  standard library constraints, imported top-level facts and pins stay fixed.
- Eligible rules also include positive top-level conjuncts of main-module
  facts and run conditions. Local parameterless predicate calls in those
  positions are expanded. Explicit quantifiers, disjunctions and
  parameterized calls stay intact.
- Checking `A implies B` keeps `not B` fixed and allows the assumptions in
  `A` to be relaxed. Other checks keep the entire negated assertion fixed.
- The extra links are for static, single-scope commands. Temporal models,
  scope ranges and chained commands are unsupported.

The search uses SAT4J and works independently of the solver's unsat core.
It grows a satisfiable subset of the rules in a fixed order. It tries
consecutive rules together and uses binary search to locate the first
conflict in a failing batch. Each rejected
rule would make the retained subset inconsistent. The rejected rules form
an **inclusion-minimal correction set**. Different corrections may have
different sizes. To find another, Malatium requires at least one rule from
each previous correction to hold. Pinning a rule requires it to hold in
every result of that search.

Cope and Drag shows the first reported binding and up to eight tuples per
operand. Direct binary field reads can highlight edges. Derived values
do not establish provenance. Some expressions have only source evidence.
The optional solver core appears separately.

## Build and test

Use a JDK 17+, native Node 24, Yarn Classic, Python 3.9+, bash, git, curl,
patch and shasum. From a fresh clone, run

```sh
export CND_REPO="$PWD/build/copeanddrag"
git clone https://github.com/sidprasad/copeanddrag.git "$CND_REPO"
git -C "$CND_REPO" checkout --detach 6bd2786265c7f20fc2a97fa0e57df1bb13ff4aae
yarn --cwd "$CND_REPO" install --frozen-lockfile
./build.sh --ui
./test.sh --http
./package.sh
```

The scripts use a clean archive of the pinned Cope and Drag revision.
An existing checkout with dependencies installed also works. The default
is `../copeanddrag`. The build verifies the Alloy release, three upstream
source files and the D3 asset. Set `ALLOY_JAR` to supply Alloy 6.2.0 locally
or `CORE_REPO` to use Spytial Core's vendored D3. Run `./build.sh` to reuse
the browser bundle after Java-only changes.

Tests compare clause subsets against fresh Alloy parses, enumerate minimal
corrections for small models, and exercise Swing, the worker, the evaluator,
the HTTP handler and Cope and Drag's rendered SVG in jsdom. Without
`--http`, tests use standard I/O and in-memory requests without opening
a socket. The package script produces `dist/Malatium.zip`.

For a browser-only session with a live solver, run

```sh
java -cp dist/Malatium.jar org.alloytools.counterfactual.Explore examples/placement.als 0
```

Open the local URL printed by the process. The Analyzer and standalone
launcher serve Cope and Drag on loopback only. Closing the process ends
the session. See [NOTICE.txt](NOTICE.txt) for upstream credits.
