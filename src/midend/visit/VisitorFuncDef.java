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

    /**
     * 对应文法：FuncDef → FuncType Ident '(' [FuncFParams] ')' Block
     * 作用：处理普通函数定义，包括创建函数对象、入口基本块以及参数初始化
     */
    public void visitFuncDef(FuncDef funcDef) {
        // 对应推导式：FuncType → 'void' | 'int'
        IrType returnType = getFuncReturnType(funcDef.getFuncType().getTypeToken().getTokenContent());
        String functionName = funcDef.getFuncName().getTokenContent();

        // 创建 LLVM 函数对象
        IrFunction function = builder.createFunction(
                coordinator.getModule(),
                functionName,
                returnType);
        coordinator.setCurrentFunction(function);

        // 创建函数入口基本块 (Entry Block)
        IrBasicBlock entryBlock = builder.createBasicBlock(function);
        coordinator.setCurrentBlock(entryBlock);

        // 处理函数形参：FuncFParams → FuncFParam { ',' FuncFParam }
        FuncFParams param = funcDef.getFuncFParams();
        if (param != null) {
            List<FuncFParam> params = param.getParams();
            for (int i = 0; i < params.size(); i++) {
                processFunctionParameter(function, params.get(i), i);
            }
        }

        // 递归进入函数体：Block → '{' { BlockItem } '}'
        coordinator.getBlockVisitor().visitBlock(funcDef.getBlock());

        // 隐式返回处理：如果基本块末尾没有终止符，自动添加 ret
        if (!coordinator.isCurrentBlockTerminated()) {
            if (function.getReturnType().isVoidType()) {
                builder.createRetVoid(coordinator.getCurrentBlock());
            } else {
                // int 函数默认返回 0 (保证 IR 闭合)
                builder.createRet(coordinator.getCurrentBlock(), new IrConstantInt(IrBaseType.INT32, 0));
            }
        }
        coordinator.setCurrentFunction(null);
        coordinator.setCurrentBlock(null);
    }

    /**
     * 对应文法：MainFuncDef → 'int' 'main' '(' ')' Block
     * 作用：处理程序入口 main 函数
     */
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

    /**
     * 对应文法：FuncFParam → BType Ident [ '[' ']' ]
     * 作用：处理单个函数参数。
     * 对于数组参数传地址 (i32*)，对于普通变量则 alloca 后 store，方便 SSA 处理。
     */
    private void processFunctionParameter(IrFunction function, FuncFParam param, int index) {
        ValueSymbol symbol = param.getSymbol();

        IrType paramType;
        if (symbol.isArray()) {
            // 参数数组本质是 i32*
            paramType = IrPointerType.get(IrBaseType.INT32);
        } else {
            paramType = IrBaseType.INT32;
        }

        // 创建函数形参对象
        IrParameter parameter = builder.createParameter(
                function,
                param.getIdent().getTokenContent(),
                paramType,
                index);

        if (symbol.isArray()) {
            // 数组参数直接将指针作为值记录在符号表中
            symbol.setIrValue(parameter);
        } else {
            // 普通常量参数先进行 alloca 拷贝到局部变量中，便于后续优化
            IrBasicBlock entryBlock = coordinator.getCurrentBlock();
            AllocateInstr allocaPtr = builder.createAlloca(entryBlock, paramType, symbol.getSymbolName());

            builder.createStore(entryBlock, parameter, allocaPtr);
            symbol.setIrValue(allocaPtr);
        }
    }

    /**
     * 对应文法：FuncType → 'void' | 'int'
     */
    private IrType getFuncReturnType(String funcType) {
        if (funcType.equals("void")) {
            return IrBaseType.VOID;
        } else if (funcType.equals("int")) {
            return IrBaseType.INT32;
        }
        throw new RuntimeException("Unknown function type: " + funcType);
    }
}
