# Malatium

Malatium is a fork of [the Alloy Analyzer](https://github.com/AlloyTools/org.alloytools.alloy) that has extra support for debugging unsatisfiable/inconsistent specifications.

- When a command is UNSAT, Malatium looks for a near miss in the same scope.
It shows an instance and a minimal set of constraints you’d have to relax
to make it possible. This works for static commands with a single scope.

- Malatium uses [Cope and Drag](https://github.com/sidprasad/copeanddrag) instead of Alloy’s default visualizer. Visualizations open in your browser.

## Install and run

Malatium runs alongside Alloy and needs [Java 17 or later](https://adoptium.net/temurin/releases/?version=17).
Cope and Drag is included.

### macOS and Linux

Run this in a terminal to [install](install.sh) or update Malatium.

```sh
curl -fsSL https://github.com/sidprasad/malatium/releases/latest/download/install.sh | bash
```

The installer verifies the ZIP’s SHA-256 checksum and installs it under
`~/.local/share/malatium`. It leaves your shell settings alone and exits without
opening the Analyzer.

Start the Analyzer whenever you’re ready.

```sh
~/.local/bin/malatium
```

If `~/.local/bin` is on your `PATH`, use `malatium` or `malatium path/to/model.als`.
Run `~/.local/bin/malatium --version` to check the installed version.

### Windows or manual installation

[Download Malatium.zip](https://github.com/sidprasad/malatium/releases/latest/download/Malatium.zip)
and extract it. In the extracted `Malatium` folder, run

```sh
java -jar dist/Malatium.jar gui
```

On macOS you can also double-click `Launch-Alloy.command`.

## Why Malatium?

Because I am a huge nerd. Malatium is an **alloy** that lets people see counterfactuals
in [the Cosmere](https://coppermind.net/wiki/Malatium). 


## Build from source

With JDK 17+ and Python 3.9+ installed, run

```sh
./build.sh && ./test.sh && ./package.sh
```

Each build checks the [latest Cope and Drag release](https://github.com/sidprasad/copeanddrag/releases/latest)
and verifies `sterling-alloy.zip` against its published SHA-256 checksum.
The bundled viewer version is recorded in `web/version.json` inside the JAR.

To publish a release, bump `VERSION` on `main`. After the build and tests
pass, GitHub Actions tags the commit (e.g. `v0.1.0`) and publishes `Malatium.zip`, its checksum, and `install.sh`.
