package midend.visit;

import frontend.ast.CompUnit;
import frontend.ast.Node;
import frontend.ast.decl.*;
import frontend.ast.exp.ConstExp;
import frontend.ast.exp.Exp;
import frontend.ast.func.FuncDef;
import frontend.ast.func.MainFuncDef;
import midend.IrBuilder;
import midend.llvm.constant.IrConstant;
import midend.llvm.constant.IrConstantArray;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrGlobalValue;
import midend.symbol.ValueSymbol;

import java.util.ArrayList;
import java.util.List;

public class VisitorDecl {
    private final IrBuilder builder;
    private final Visitor coordinator;
    private int staticVarCounter = 0;

    public VisitorDecl(Visitor coordinator) {
        this.builder = coordinator.getBuilder();
        this.coordinator = coordinator;
    }

    /**
     * 对应文法：CompUnit → {Decl} {FuncDef} MainFuncDef
     * 作用：作为生成 IR 的总入口，依次处理全局声明（常量/变量）和各个函数定义
     */
    public void visitCompUnit(CompUnit compUnit) {
        List<Node> decls = compUnit.getDecls();

        // 处理全局声明项
        for (Node decl : decls) {
            // 对应推导式：Dec1 → ConstDec1 | VarDec1
            if (decl instanceof ConstDecl) {
                visitConstDecl((ConstDecl) decl);
            } else if (decl instanceof VarDecl) {
                visitVarDecl((VarDecl) decl);
            }
        }

        // 处理各个非主函数定义：FuncDef → FuncType Ident '(' [FuncFParams] ')' Block
        List<FuncDef> funcDefs = compUnit.getFuncDefs();
        for (FuncDef funcDef : funcDefs) {
            coordinator.getFuncDefVisitor().visitFuncDef(funcDef);
        }

        // 处理主函数定义：MainFuncDef → 'int' 'main' '(' ')' Block
        MainFuncDef mainFunc = compUnit.getMainFuncDef();
        if (mainFunc != null) {
            coordinator.getFuncDefVisitor().visitMainFuncDef(mainFunc);
        }
    }

    private void visitConstDecl(ConstDecl constDecl) {
        List<ConstDef> constDefs = constDecl.getConstDefs();
        for (ConstDef constDef : constDefs) {
            visitConstDef(constDef);
        }
    }

    public void visitVarDecl(VarDecl varDecl) {
        visitVarDecl(varDecl, true);
    }

    public void visitVarDecl(VarDecl varDecl, boolean isGlobal) {
        boolean isStatic = varDecl.isStatic();
        if (isGlobal) {
            for (VarDef varDef : varDecl.getVarDefs()) {
                visitGlobalVarDef(varDef, isStatic);
            }
        } else {
            if (isStatic) {
                visitLocalStaticVarDecl(varDecl);
            } else {
                // 普通局部变量：这不在 VisitorDecl 处理
                throw new RuntimeException("Local non-static variables should be handled in VisitorBlock");
            }
        }
    }

    /**
     * 对应文法：ConstDef → Ident [ '[' ConstExp ']' ] '=' ConstInitVal
     * 作用：处理全局常量定义。根据 SysY 要求，常量必须在编译时求值。
     */
    private void visitConstDef(ConstDef constDef) {
        ValueSymbol symbol = constDef.getSymbol();
        String varName = symbol.getSymbolName();

        boolean isArray = symbol.isArray();
        if (isArray) {
            // 处理全局常量数组
            int arraySize = symbol.getArraySize();
            IrArrayType arrayType = new IrArrayType(arraySize, IrBaseType.INT32);
            ConstInitVal initVal = symbol.getConstInitVal();
            // 编译时求出整个数组的常量值
            IrConstantArray initArray = evaluateConstArrayInitVal(initVal, arrayType);

            // 在 IR Module 的全局区分配该数组空间
            IrGlobalValue globalArray = builder.createGlobalValue(
                    coordinator.getModule(),
                    arrayType,
                    "@" + varName,
                    initArray,
                    true);
            symbol.setIrValue(globalArray);
        } else {
            // 处理全局单值常量
            ConstInitVal initVal = symbol.getConstInitVal();
            // 调用符号表的 calculate 进行编译期求值 (CTFE)
            int value = initVal.calculate();

            IrConstantInt initConst = builder.createConstantInt32(value);

            // 在全局区分配内存，标记为常量 (true)
            IrGlobalValue globalVar = builder.createGlobalValue(
                    coordinator.getModule(),
                    IrBaseType.INT32,
                    "@" + varName,
                    initConst,
                    true);
            symbol.setIrValue(globalVar);
        }
    }

    /**
     * 对应文法：VarDef → Ident [ '[' ConstExp ']' ] | Ident [ '[' ConstExp ']' ] '='
     * InitVal
     * 作用：处理全局普通变量定义。
     */
    private void visitGlobalVarDef(VarDef varDef, boolean isStatic) {
        ValueSymbol symbol = varDef.getSymbol();
        String varName = symbol.getSymbolName();

        boolean isArray = symbol.isArray();
        if (isArray) {
            // 全局变量数组
            int arraySize = symbol.getArraySize();
            IrArrayType arrayType = new IrArrayType(arraySize, IrBaseType.INT32);

            IrConstantArray initArray;
            if (symbol.hasInitVal()) {
                // 如果有初始值，进行求值
                InitVal initVal = symbol.getInitVal();
                initArray = evaluateArrayInitVal(initVal, arrayType);
            } else {
                // 如果没有初始值，根据语义要求填充 0 (ZeroInitializer)
                initArray = builder.createZeroInitializer(arrayType);
            }

            IrGlobalValue globalArray = builder.createGlobalValue(
                    coordinator.getModule(),
                    arrayType,
                    "@" + varName + "." + staticVarCounter++,
                    initArray,
                    false,
                    isStatic);
            symbol.setIrValue(globalArray);
        } else {
            // 全局单值变量
            IrConstantInt initConst;
            if (symbol.hasInitVal()) {
                InitVal initVal = symbol.getInitVal();
                int value = initVal.calculate();
                initConst = builder.createConstantInt32(value);
            } else {
                // 无初始值的全局变量默认为 0
                initConst = builder.createConstantInt32(0);
            }

            IrGlobalValue globalVar = builder.createGlobalValue(
                    coordinator.getModule(),
                    IrBaseType.INT32,
                    "@" + varName + "." + staticVarCounter++,
                    initConst,
                    false,
                    isStatic);

            symbol.setIrValue(globalVar);
        }
    }

    public void visitLocalStaticVarDecl(VarDecl varDecl) {
        for (VarDef varDef : varDecl.getVarDefs()) {
            visitLocalStaticVarDef(varDef);
        }
    }

    /**
     * 作用：处理局部静态变量（static）。
     * 虽然在 Stmt 内部定义，但在 IR 层面上，它们被放在全局存储区，且具有唯一命名后缀
     */
    private void visitLocalStaticVarDef(VarDef varDef) {
        ValueSymbol symbol = varDef.getSymbol();
        String varName = symbol.getSymbolName();

        // 构造全局唯一的 LLVM 标识符，格式为：函数名.变量名.计数器
        String globalName = coordinator.getCurrentFunction().getName() + "." + varName;

        boolean isArray = symbol.isArray();
        if (isArray) {
            int arraySize = symbol.getArraySize();
            IrArrayType arrayType = new IrArrayType(arraySize, IrBaseType.INT32);

            IrConstantArray initArray;
            if (symbol.hasInitVal()) {
                InitVal initVal = symbol.getInitVal();
                initArray = evaluateArrayInitVal(initVal, arrayType);
            } else {
                // 局部静态变量未初始化时也必须默认为 0
                initArray = builder.createZeroInitializer(arrayType);
            }
            IrGlobalValue staticArray = builder.createGlobalValue(
                    coordinator.getModule(),
                    arrayType,
                    "@" + globalName + "." + staticVarCounter++,
                    initArray,
                    false,
                    true);
            symbol.setIrValue(staticArray);
        } else {
            IrConstantInt initConst;
            if (symbol.hasInitVal()) {
                InitVal initVal = symbol.getInitVal();
                int value = initVal.calculate();
                initConst = builder.createConstantInt32(value);
            } else {
                initConst = builder.createConstantInt32(0);
            }

            IrGlobalValue staticVar = builder.createGlobalValue(
                    coordinator.getModule(),
                    IrBaseType.INT32,
                    "@" + globalName + "." + staticVarCounter++,
                    initConst,
                    false,
                    true);
            symbol.setIrValue(staticVar);
        }
    }

    private IrConstantArray evaluateConstArrayInitVal(ConstInitVal initVal, IrArrayType arrayType) {
        List<ConstExp> elements = initVal.getValues();
        List<IrConstant> constElements = new ArrayList<>();

        for (int i = 0; i < arrayType.getLength(); i++) {
            if (i < elements.size()) {
                ConstExp elem = elements.get(i);
                int value = elem.calculate();
                constElements.add(builder.createConstantInt32(value));
            } else {
                constElements.add(builder.createConstantInt32(0));
            }
        }
        return builder.createConstantArray(arrayType, constElements);
    }

    private IrConstantArray evaluateArrayInitVal(InitVal initVal, IrArrayType arrayType) {
        List<Exp> elements = initVal.getValues();
        List<IrConstant> constElements = new ArrayList<>();

        for (int i = 0; i < arrayType.getLength(); i++) {
            if (i < elements.size()) {
                Exp elem = elements.get(i);
                int value = elem.calculate();
                constElements.add(builder.createConstantInt32(value));
            } else {
                constElements.add(builder.createConstantInt32(0));
            }
        }
        return builder.createConstantArray(arrayType, constElements);
    }
}
