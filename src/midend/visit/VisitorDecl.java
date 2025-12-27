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

    public void visitCompUnit(CompUnit compUnit) {
        List<Node> decls = compUnit.getDecls();

        for (Node decl : decls) {
            if (decl instanceof ConstDecl) {
                visitConstDecl((ConstDecl) decl);
            } else if (decl instanceof VarDecl) {
                visitVarDecl((VarDecl) decl);
            }
        }

        List<FuncDef> funcDefs = compUnit.getFuncDefs();
        for (FuncDef funcDef : funcDefs) {
            coordinator.getFuncDefVisitor().visitFuncDef(funcDef);
        }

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

    private void visitConstDef(ConstDef constDef) {
        ValueSymbol symbol = constDef.getSymbol();
        String varName = symbol.getSymbolName();

        boolean isArray = symbol.isArray();
        if (isArray) {
            int arraySize = symbol.getArraySize();
            IrArrayType arrayType = new IrArrayType(arraySize, IrBaseType.INT32);
            ConstInitVal initVal = symbol.getConstInitVal();
            IrConstantArray initArray = evaluateConstArrayInitVal(initVal, arrayType);

            IrGlobalValue globalArray = builder.createGlobalValue(
                    coordinator.getModule(),
                    arrayType,
                    "@" + varName,
                    initArray,
                    true);
            symbol.setIrValue(globalArray);
        } else {
            ConstInitVal initVal = symbol.getConstInitVal();
            int value = initVal.calculate();

            IrConstantInt initConst = builder.createConstantInt32(value);

            IrGlobalValue globalVar = builder.createGlobalValue(
                    coordinator.getModule(),
                    IrBaseType.INT32,
                    "@" + varName,
                    initConst,
                    true);
            symbol.setIrValue(globalVar);
        }
    }

    private void visitGlobalVarDef(VarDef varDef, boolean isStatic) {
        ValueSymbol symbol = varDef.getSymbol();
        String varName = symbol.getSymbolName();

        boolean isArray = symbol.isArray();
        if (isArray) {
            int arraySize = symbol.getArraySize();
            IrArrayType arrayType = new IrArrayType(arraySize, IrBaseType.INT32);

            IrConstantArray initArray;
            if (symbol.hasInitVal()) {
                InitVal initVal = symbol.getInitVal();
                initArray = evaluateArrayInitVal(initVal, arrayType);
            } else {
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
            IrConstantInt initConst;
            if (symbol.hasInitVal()) {
                InitVal initVal = symbol.getInitVal();
                int value = initVal.calculate();
                initConst = builder.createConstantInt32(value);
            } else {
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

    private void visitLocalStaticVarDef(VarDef varDef) {
        ValueSymbol symbol = varDef.getSymbol();
        String varName = symbol.getSymbolName();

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
