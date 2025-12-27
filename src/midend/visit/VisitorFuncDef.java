package midend.visit;

import frontend.ast.func.FuncDef;
import frontend.ast.func.FuncFParam;
import frontend.ast.func.FuncFParams;
import frontend.ast.func.MainFuncDef;
import midend.IrBuilder;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.instr.AllocateInstr;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrParameter;
import midend.symbol.ValueSymbol;

import java.util.List;

public class VisitorFuncDef {
    private final Visitor coordinator;
    private final IrBuilder builder;

    public VisitorFuncDef(Visitor coordinator) {
        this.coordinator = coordinator;
        this.builder = coordinator.getBuilder();
    }

    public void visitFuncDef(FuncDef funcDef) {
        IrType returnType = getFuncReturnType(funcDef.getFuncType().getTypeToken().getTokenContent());
        String functionName = funcDef.getFuncName().getTokenContent();
        IrFunction function = builder.createFunction(
                coordinator.getModule(),
                functionName,
                returnType);
        coordinator.setCurrentFunction(function);
        IrBasicBlock entryBlock = builder.createBasicBlock(function);
        coordinator.setCurrentBlock(entryBlock);

        FuncFParams param = funcDef.getFuncFParams();
        if (param != null) {
            List<FuncFParam> params = param.getParams();
            for (int i = 0; i < params.size(); i++) {
                processFunctionParameter(function, params.get(i), i);
            }
        }

        coordinator.getBlockVisitor().visitBlock(funcDef.getBlock());
        if (!coordinator.isCurrentBlockTerminated()) {
            if (function.getReturnType().isVoidType()) {
                builder.createRetVoid(coordinator.getCurrentBlock());
            } else {
                builder.createRet(coordinator.getCurrentBlock(), new IrConstantInt(IrBaseType.INT32, 0));
            }
        }
        coordinator.setCurrentFunction(null);
        coordinator.setCurrentBlock(null);
    }

    public void visitMainFuncDef(MainFuncDef mainFuncDef) {
        IrFunction function = builder.createFunction(
                coordinator.getModule(),
                "main",
                IrBaseType.INT32);
        coordinator.setCurrentFunction(function);
        IrBasicBlock entryBlock = builder.createBasicBlock(function);
        coordinator.setCurrentBlock(entryBlock);
        coordinator.getBlockVisitor().visitBlock(mainFuncDef.getBlock());
        coordinator.setCurrentFunction(null);
        coordinator.setCurrentBlock(null);
    }

    private void processFunctionParameter(IrFunction function, FuncFParam param, int index) {
        ValueSymbol symbol = param.getSymbol();

        IrType paramType;
        if (symbol.isArray()) {
            paramType = IrPointerType.get(IrBaseType.INT32);
        } else {
            paramType = IrBaseType.INT32;
        }

        IrParameter parameter = builder.createParameter(
                function,
                param.getIdent().getTokenContent(),
                paramType,
                index);

        if (symbol.isArray()) {
            symbol.setIrValue(parameter);
        } else {
            IrBasicBlock entryBlock = coordinator.getCurrentBlock();
            AllocateInstr allocaPtr = builder.createAlloca(entryBlock, paramType, symbol.getSymbolName());

            builder.createStore(entryBlock, parameter, allocaPtr);
            symbol.setIrValue(allocaPtr);
        }
    }

    private IrType getFuncReturnType(String funcType) {
        if (funcType.equals("void")) {
            return IrBaseType.VOID;
        } else if (funcType.equals("int")) {
            return IrBaseType.INT32;
        }
        throw new RuntimeException("Unknown function type: " + funcType);
    }
}
