package midend.symbol;

public enum SymbolType {
    CONST("ConstInt"),                         // const int a = 10;
    CONST_ARRAY("ConstIntArray"),             // const int arr[10] = {...};
    VAR("Int"),                             // int a;
    ARRAY("IntArray"),                         // int arr[10];
    STATIC_VAR("StaticInt"),               // static int a;
    STATIC_ARRAY("StaticIntArray"),           // static int arr[10];
    INT_FUNC("IntFunc"),
    VOID_FUNC("VoidFunc");

    private final String typeName;

    SymbolType(String typeName) { this.typeName = typeName; }

    @Override
    public String toString() { return typeName; }
}
