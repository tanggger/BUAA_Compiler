package optimize;

import backend.mips.Register;
import midend.llvm.instr.Instruction;
import midend.llvm.instr.phi.PhiInstr;
import midend.llvm.value.IrBasicBlock;
import midend.llvm.value.IrFunction;
import midend.llvm.value.IrValue;

import java.util.*;

public class RegisterAllocator {
    private final IrFunction irFunction;
    private final ArrayList<Register> registerSet;                  // 可用的寄存器池
    private final HashMap<Register, IrValue> registerValueMap;      // 物理寄存器 -> 正占着他的值
    private final HashMap<IrValue, Register> valueRegisterMap;      // 值 -> 被分配的物理寄存器

    public RegisterAllocator(IrFunction irFunction) {
        this.irFunction = irFunction;
        this.registerSet = Register.getUsableRegisters();
        this.registerValueMap = new HashMap<>();
        this.valueRegisterMap = irFunction.getValueRegisterMap();
    }

    public void allocate(IrBasicBlock entryBlock) {
        HashMap<IrValue, Instruction> lastUseMap = new HashMap<>();     // 记录每一个变量在本个基本块最后一次被使用的时候
        HashSet<IrValue> defineSet =  new HashSet<>();                  // 本块产生的新的变量
        HashSet<IrValue> neverUseAfterSet = new HashSet<>();            // 在本块之后不再使用的变量（标记回收）

        // 找出哪些指令是变量最后一次使用的时机
        recordLastUse(entryBlock, lastUseMap);

        // 给本块指令分发寄存器
        allocateOneBlock(entryBlock, lastUseMap, defineSet, neverUseAfterSet);

        // 顺着支配树到下一级的基本块
        for (IrBasicBlock childBlock : entryBlock.getDirectDominateBlocks()) {
            allocateChildBlock(childBlock);
        }

        // 离开此块时回收定义的寄存器，并回滚状态
        freeDefineValueRegister(defineSet);
        reCoverRegisterValueMap(defineSet, neverUseAfterSet);
    }

    private void recordLastUse(IrBasicBlock irBasicBlock, HashMap<IrValue, Instruction> lastUseMap) {
        for (Instruction instruction : irBasicBlock.getInstructions()) {
            for (IrValue useValue : instruction.getUseValueList()) {
                lastUseMap.put(useValue, instruction);
            }
        }
    }

    private void allocateOneBlock(IrBasicBlock irBasicBlock, HashMap<IrValue, Instruction> lastUseMap,
                                    HashSet<IrValue> defineSet, HashSet<IrValue> neverUseAfterSet) {
        for (Instruction instruction : irBasicBlock.getInstructions()) {
            allocateInstruction(instruction, defineSet);
            checkAndFreeRegister(instruction, lastUseMap, neverUseAfterSet);
        }
    }

    private void checkAndFreeRegister(Instruction instruction, HashMap<IrValue, Instruction> lastUseMap,
                                      HashSet<IrValue> neverUseAfterSet) {
        if (instruction instanceof PhiInstr) {
            return;
        }
        ArrayList<IrValue> usedValueList = instruction.getUseValueList();
        for (IrValue usedValue : usedValueList) {
            // 如果这个变量被分配了寄存器 且 当前指令是它在本块的最后一次出场
            // 且该变量不在 out 集合里面
            if (valueRegisterMap.containsKey(usedValue) && lastUseMap.get(usedValue) == instruction &&
                !instruction.isBlockOutValue(usedValue)) {
                registerValueMap.remove(valueRegisterMap.get(usedValue));
                neverUseAfterSet.add(usedValue);
            }
        }
    }

    private void allocateInstruction(Instruction instruction, HashSet<IrValue> defineSet) {
        // 如果是不产生值的指令，直接跳过
        if (!instruction.defValue()) {
            return;
        }
        defineSet.add(instruction);
        Set<Register> allocatedRegister = registerValueMap.keySet();

        for (Register register : registerSet) {
            if (!allocatedRegister.contains(register)) {
                this.registerValueMap.put(register, instruction);
                this.valueRegisterMap.put(instruction, register);
                break;
            }
        }
    }

    private void allocateChildBlock(IrBasicBlock visitBlock) {
        HashMap<Register, IrValue> bufferMap = new HashMap<>();
        Set<Register> registerSet = new HashSet<>(registerValueMap.keySet());

        // 清理：如果父块传下来的寄存器里的值在 visitBlock 入口处并不活跃
        // 那说明在子树的分支里这个寄存器是空闲的，暂时从 registerValueMap 踢出去，增加子块的可用空间
        for (Register register : registerSet) {
            IrValue registerValue = registerValueMap.get(register);
            if (!visitBlock.getInValueSet().contains(registerValue)) {
                bufferMap.put(register, registerValue);
                this.registerValueMap.remove(register);
            }
        }
        this.allocate(visitBlock);

        // 恢复：从子块回来时，要把状态同步回父块的样子
        for (Register register : bufferMap.keySet()) {
            this.registerValueMap.put(register, bufferMap.get(register));
        }
    }

    private void freeDefineValueRegister(HashSet<IrValue> defineSet) {
        for (IrValue value : defineSet) {
            if (this.valueRegisterMap.containsKey(value) && defineSet.contains(value)) {
                this.registerValueMap.remove(this.valueRegisterMap.get(value));
            }
        }
    }

    private void reCoverRegisterValueMap(HashSet<IrValue> defineSet,
                                         HashSet<IrValue> neverUseAfterSet) {
        for (IrValue value : neverUseAfterSet) {
            if (this.valueRegisterMap.containsKey(value) && !defineSet.contains(value)) {
                this.registerValueMap.put(this.valueRegisterMap.get(value), value);
            }
        }
    }
}
