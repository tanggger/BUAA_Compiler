package midend;

import frontend.ast.CompUnit;

public class SemanticAnalyzer {
    public void analyze(CompUnit compUnit) {
        compUnit.visit();
    }
}