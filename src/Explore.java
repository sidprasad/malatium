package org.alloytools.counterfactual;

import java.io.*;
import org.alloytools.counterfactual.Bridge.Session;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import edu.mit.csail.sdg.alloy4.*;
import edu.mit.csail.sdg.parser.*;
import edu.mit.csail.sdg.translator.*;

/** Optional command-line launcher. The normal JAR entry point is the Analyzer. */
public final class Explore {
    private static Session solve(String file, int index) throws IOException {
        if (file.toLowerCase(Locale.ROOT).endsWith(".xml"))
            return new Session(Result.fromXml(new File(file)), null, false);
        A4Options opt = new A4Options();
        opt.originalFilename = new File(file).getCanonicalPath();
        Map<String,String> sources = new LinkedHashMap<>();
        var world = CompUtil.parseEverything_fromFile(A4Reporter.NOP, sources, opt.originalFilename, 1);
        var c = world.getAllCommands().get(index);
        var sol = TranslateAlloyToKodkod.execute_command(A4Reporter.NOP, world.getAllReachableSigs(), c, opt);
        if (!sol.satisfiable() && !Result.eligible(c, world.getAllReachableSigs()))
            throw new IllegalArgumentException("Near misses require a static command with a single scope.");
        var result = Result.capture(sources, opt, 1, index, c, sol, world.getAllReachableUserDefinedFunc());
        SolutionEnumerator next = sol.satisfiable() && sol.isIncremental() ? new SolutionEnumerator() {
            private A4Solution current = sol;
            public String next(int mode) throws Exception {
                var candidate = current.fork(mode);
                if (!candidate.satisfiable()) return null;
                current = candidate;
                return Result.xml(current, world.getAllReachableUserDefinedFunc());
            }
        } : null;
        return new Session(result, next, Result.isTrace(sol));
    }

    static Result run(String file, int index) throws IOException {
        return solve(file, index).result();
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.err.println("Explore MODEL.als|INSTANCE.xml [COMMAND_INDEX] [--stdio]");
            return;
        }
        boolean stdio = args[args.length - 1].equals("--stdio");
        var s = solve(args[0], args.length > (stdio ? 2 : 1) ? Integer.parseInt(args[1]) : 0);
        if (stdio) {
            Provider provider = s.provider();
            var reader = new BufferedReader(new InputStreamReader(System.in, UTF_8));
            String line;
            while ((line = reader.readLine()) != null) System.out.println(provider.respond(line));
        } else {
            System.out.println(Bridge.start(Bridge.register(s)));
            new java.util.concurrent.CountDownLatch(1).await();
        }
    }
}
