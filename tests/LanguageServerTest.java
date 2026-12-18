package org.alloytools.alloy.lsp.provider;

import org.alloytools.counterfactual.Bridge;
import org.alloytools.counterfactual.Result;

public class LanguageServerTest {
    public static void check(Result unsat, Result sat) {
        var service = new AlloyTextDocumentService(null);
        var messages = service.solverCallbackMsgToAlloyMsg(new Object[]{"cnd",unsat}).getLeft();
        assert messages.size() == 1 && Bridge.isResult(messages.get(0).link);
        assert messages.get(0).message.trim().equals("Explore counterfactuals");
        var link = service.solverCallbackMsgToAlloyMsg(
            new Object[]{"sat",true,-1,"build/lsp.xml","CNF: test",1L}).getLeft().get(0);
        assert link.link.equals("XML: build/lsp.xml") && link.message.contains("Counterexample");
        assert service.solverCallbackMsgToAlloyMsg(
            new Object[]{"cnd",sat,"build/lsp.xml",true,false}).getLeft().isEmpty();
        System.out.println("PASS  language server result links");
    }
}
