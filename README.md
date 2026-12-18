# Malatium

Malatium is a fork of [the Alloy Analyzer](https://github.com/AlloyTools/org.alloytools.alloy) that has extra support for debugging unsatisfiable/inconsistent specifications.

- When a command is UNSAT, Malatium looks for a near miss in the same scope.
It shows an instance and a minimal set of constraints you’d have to relax
to make it possible. This works for static commands with a single scope.

- Malatium uses [Cope and Drag](https://github.com/sidprasad/copeanddrag) instead of Alloy’s default visualizer. Visualizations open in your browser.

## Why Malatium?

Because I am a huge nerd. Malatium is an **alloy** that lets people see counterfactuals
in [the Cosmere](https://coppermind.net/wiki/Malatium). 


## Build from source

With JDK 17+, Node 24, Yarn Classic and Python 3.9+ installed, run

```sh
export CND_REPO="$PWD/build/copeanddrag"
git clone https://github.com/sidprasad/copeanddrag.git "$CND_REPO"
git -C "$CND_REPO" checkout --detach 7f51f06190db7ed24c651716f1308f72402f6903
yarn --cwd "$CND_REPO" install --frozen-lockfile
./build.sh --ui && ./test.sh && ./package.sh
```

To publish a release, bump `VERSION` on `main`. After the build and tests
pass, GitHub Actions tags the commit (e.g. `v0.1.0`) and publishes `Malatium.zip`.
