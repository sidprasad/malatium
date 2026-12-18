package org.alloytools.counterfactual;

import java.io.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import edu.mit.csail.sdg.alloy4.*;
import edu.mit.csail.sdg.parser.*;
import edu.mit.csail.sdg.translator.*;

/** Optional command-line launcher. The normal JAR entry point is the Analyzer. */
public final class Explore {
    static Result run(String file, int index) throws IOException {
        A4Options opt = new A4Options();
        opt.originalFilename = new File(file).getCanonicalPath();
        Map<String,String> sources = new LinkedHashMap<>();
        var world = CompUtil.parseEverything_fromFile(A4Reporter.NOP, sources, opt.originalFilename, 1);
        var c = world.getAllCommands().get(index);
        if (!Result.eligible(c, world.getAllReachableSigs()))
            throw new IllegalArgumentException("Choose a static command with a single scope.");
        var sol = TranslateAlloyToKodkod.execute_command(A4Reporter.NOP, world.getAllReachableSigs(), c, opt);
        return Result.capture(sources, opt, 1, index, c, sol);
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.err.println("Explore MODEL.als [COMMAND_INDEX] [--stdio]");
            return;
        }
        Result r = run(args[0], args.length > 1 ? Integer.parseInt(args[1]) : 0);
        if (args.length > 2 && args[2].equals("--stdio")) {
            Provider provider = new Provider(r);
            var reader = new BufferedReader(new InputStreamReader(System.in, UTF_8));
            String line;
            while ((line = reader.readLine()) != null) System.out.println(provider.respond(line));
        } else {
            System.out.println(Bridge.start(Bridge.register(r)));
            new java.util.concurrent.CountDownLatch(1).await();
        }
    }
}
