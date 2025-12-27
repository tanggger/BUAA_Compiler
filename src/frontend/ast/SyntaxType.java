package frontend.ast;

public enum SyntaxType {
    CompUnit("CompUnit"),
    Decl("Decl"),
    ConstDecl("ConstDecl"),
    BType("BType"),
    ConstDef("ConstDef"),
    ConstInitVal("ConstInitVal"),
    VarDecl("VarDecl"),
    VarDef("VarDef"),
    InitVal("InitVal"),
    FuncDef("FuncDef"),
    MainFuncDef("MainFuncDef"),
    FuncType("FuncType"),
    FuncFParams("FuncFParams"),
    FuncFParam("FuncFParam"),
    Block("Block"),
    BlockItem("BlockItem"),
    Stmt("Stmt"),
    ForStmt("ForStmt"),
    Exp("Exp"),
    Cond("Cond"),
    LVal("LVal"),
    PrimaryExp("PrimaryExp"),
    Number("Number"),
    UnaryExp("UnaryExp"),
    UnaryOp("UnaryOp"),
    FuncRParams("FuncRParams"),
    MulExp("MulExp"),
    AddExp("AddExp"),
    RelExp("RelExp"),
    EqExp("EqExp"),
    LAndExp("LAndExp"),
    LOrExp("LOrExp"),
    ConstExp("ConstExp");

    private final String name;

    SyntaxType(String name) {
        this.name = name;
    }

    @Override
    public String toString() {
        return name;
    }
}
