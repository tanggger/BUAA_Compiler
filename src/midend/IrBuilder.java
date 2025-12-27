package midend;

import midend.llvm.IrModule;
import midend.llvm.constant.IrConstant;
import midend.llvm.constant.IrConstantArray;
import midend.llvm.constant.IrConstantInt;
import midend.llvm.constant.IrConstantString;
import midend.llvm.instr.*;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;
import midend.llvm.type.IrType;
import midend.llvm.value.*;

import java.util.List;

public class IrBuilder {
    public IrModule createIrModule() {
        return new IrModule();
    }

    public IrFunction createFunction(IrModule module, String name, IrType returnType) {
        IrFunction func = new IrFunction(returnType, name);
        module.addFunction(func);
        return func;
    }

    public IrFunction createBuiltinFunction(IrModule module, String name, IrType returnType) {
        IrFunction func = IrFunction.createBuiltIn(returnType, name);
        module.addFunction(func);
        return func;
    }

    public IrParameter createParameter(IrFunction function, String name, IrType type, int index) {
        IrParameter parameter = new IrParameter(type, name, index);
        parameter.setParentFunction(function);
        function.addParameter(parameter);
        return parameter;
    }

    public IrBasicBlock createBasicBlock(String name, IrFunction function) {
        IrBasicBlock bb = new IrBasicBlock(name, function);
        function.addBasicBlock(bb);
        return bb;
    }

    public IrBasicBlock createBasicBlock(IrFunction function) {
        return createBasicBlock("", function);
    }

    public IrConstantString createConstantString(IrModule module, String name, String value) {
        IrConstantString str = new IrConstantString("@" + name, value);
        module.addConstantString(str);
        return str;
    }

    public IrConstantInt createConstantInt(IrType type, int value) {
        return new IrConstantInt(type, value);
    }

    public IrConstantInt createConstantInt32(int value) {
        return new IrConstantInt(IrBaseType.INT32, value);
    }

    public IrConstantInt createConstantInt1(int value) {
        return new IrConstantInt(IrBaseType.INT1, value);
    }

    public IrConstantInt createConstantInt8(int value) {
        return new IrConstantInt(IrBaseType.INT8, value);
    }

    public IrConstantArray createConstantArray(IrArrayType arrayType, List<IrConstant> elements) {
        return new IrConstantArray(arrayType, elements);
    }

    public IrConstantArray createZeroInitializer(IrArrayType arrayType) {
        return IrConstantArray.getZeroInitializer(arrayType);
    }

    public AllocateInstr createAlloca(IrBasicBlock block, IrType type, String name) {
        AllocateInstr instr = new AllocateInstr(type, name);
        block.addInstruction(instr);
        return instr;
    }

    public StoreInstr createStore(IrBasicBlock block, IrValue value, IrValue ptr) {
        StoreInstr instr = new StoreInstr(value, ptr, null);
        block.addInstruction(instr);
        return instr;
    }

    public LoadInstr createLoad(IrBasicBlock block, IrValue ptr, String name) {
        LoadInstr instr = new LoadInstr(ptr, name);
        block.addInstruction(instr);
        return instr;
    }

    public GepInstr createGep(IrBasicBlock block, IrValue basePtr, List<IrValue> indices, String name) {
        GepInstr instr = new GepInstr(basePtr, indices, name);
        block.addInstruction(instr);
        return instr;
    }

    public AluInstr createAlu(IrBasicBlock block, AluInstr.AluOp op, IrValue op1, IrValue op2, String name) {
        AluInstr instr = new AluInstr(op, op1, op2, name);
        block.addInstruction(instr);
        return instr;
    }

    public CompareInstr createCompare(IrBasicBlock block, CompareInstr.IcmpCond op, IrValue op1, IrValue op2, String name) {
        CompareInstr instr = new CompareInstr(op, op1, op2, name);
        block.addInstruction(instr);
        return instr;
    }

    public CompareInstr createIcmp(IrBasicBlock block, CompareInstr.IcmpCond cond,
                                   IrValue op1, IrValue op2, String name) {
        CompareInstr instr = new CompareInstr(cond, op1, op2, name);
        block.addInstruction(instr);
        return instr;
    }

    public ExtendInstr createZext(IrBasicBlock block, IrValue value, IrType toType, String name) {
        ExtendInstr instr = new ExtendInstr(value, toType, name);
        block.addInstruction(instr);
        return instr;
    }

    public TruncInstr createTrunc(IrBasicBlock block, IrValue value, IrType toType, String name) {
        TruncInstr instr = new TruncInstr(value, toType, name);
        block.addInstruction(instr);
        return instr;
    }

    public BranchInstr createBranch(IrBasicBlock block, IrValue cond,
                                    IrBasicBlock trueBlock, IrBasicBlock falseBlock) {
        BranchInstr instr = new BranchInstr(cond, trueBlock, falseBlock, null);
        block.addInstruction(instr);
        block.addSuccessor(trueBlock);
        block.addSuccessor(falseBlock);
        trueBlock.addPredecessor(block);
        falseBlock.addPredecessor(block);
        return instr;
    }

    public JumpInstr createJump(IrBasicBlock block, IrBasicBlock target) {
        JumpInstr instr = new JumpInstr(target, null);
        block.addInstruction(instr);
        block.addSuccessor(target);
        target.addPredecessor(block);
        return instr;
    }

    public ReturnInstr createRetVoid(IrBasicBlock block) {
        ReturnInstr instr = new ReturnInstr();
        block.addInstruction(instr);
        return instr;
    }

    public ReturnInstr createRet(IrBasicBlock block, IrValue value) {
        ReturnInstr instr = new ReturnInstr(value);
        block.addInstruction(instr);
        return instr;
    }

    public CallInstr createCall(IrBasicBlock block, IrFunction function, List<IrValue> args, String name) {
        CallInstr instr = new CallInstr(function, args, name);
        block.addInstruction(instr);
        return instr;
    }

    public IrGlobalValue createGlobalValue(IrModule module, IrType type, String name,
                                           IrConstant initValue, boolean isConst, boolean isInternal) {
        IrGlobalValue globalValue = new IrGlobalValue(type, name, initValue, isConst);
        globalValue.setInternal(isInternal);
        module.addGlobalValue(globalValue);
        return globalValue;
    }

    public IrGlobalValue createGlobalValue(IrModule module, IrType type, String name,
                                           IrConstant initValue, boolean isConst) {
        return createGlobalValue(module, type, name, initValue, isConst, false);
    }

    public IrPointerType createPointerType(IrType targetType) {
        return IrPointerType.get(targetType);
    }

    public IrArrayType createArrayType(IrType elementType, int length) {
        return new IrArrayType(length, elementType);
    }

}
