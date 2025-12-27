package midend.llvm.value;

import backend.mips.MipsBuilder;
import backend.mips.Register;
import backend.mips.assembly.MipsAlu;
import backend.mips.assembly.MipsLabel;
import backend.mips.assembly.MipsLsu;
import backend.mips.assembly.MipsType;
import backend.mips.assembly.fake.MarsMove;
import midend.llvm.instr.CallInstr;
import midend.llvm.instr.Instruction;
import midend.llvm.type.IrType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class IrFunction extends IrValue {
    private IrType returnType;
    private List<IrParameter> parameters;
    private List<IrBasicBlock> basicBlocks;
    private IrBasicBlock entryBlock;
    private boolean isBuiltIn;

    private final HashMap<IrValue, Register> valueRegisterMap;

    public IrFunction(IrType returnType, String name) {
        super(returnType, name);
        this.returnType = returnType;
        this.parameters = new ArrayList<>();
        this.basicBlocks = new ArrayList<>();
        this.entryBlock = null;
        this.isBuiltIn = false;
        this.valueRegisterMap = new HashMap<>();
    }

    public static IrFunction createBuiltIn(IrType returnType, String name) {
        IrFunction function = new IrFunction(returnType, name);
        function.isBuiltIn = true;
        return function;
    }

    public boolean isBuiltIn() {
        return isBuiltIn;
    }

    public IrType getReturnType() {
        return returnType;
    }

    public List<IrParameter> getParameters() {
        return parameters;
    }

    public void addParameter(IrParameter parameter) {
        this.parameters.add(parameter);
    }

    public List<IrBasicBlock> getBasicBlocks() {
        return basicBlocks;
    }

    public IrBasicBlock getEntryBlock() {
        return entryBlock;
    }

    public boolean isMainFunction() {
        return name.equals("main");
    }

    public void addBasicBlock(IrBasicBlock block) {
        this.basicBlocks.add(block);
        if (entryBlock == null) {
            entryBlock = block;
        }
    }

    public void addBasicBlock(IrBasicBlock basicBlock, IrBasicBlock afterBlock) {
        int index = this.basicBlocks.indexOf(afterBlock);
        this.basicBlocks.add(index, basicBlock);
    }

    public Map<IrValue, String> buildNameMap() {
        Map<IrValue, String> map = new HashMap<>();
        int valueCounter = 0;
        int blockCounter = 0;

        for (IrParameter parameter : parameters) {
            map.put(parameter, "%" + parameter.getName());
        }

        for (IrBasicBlock block : basicBlocks) {
            if (block == entryBlock) {
                map.put(block, name + "_entry");
                block.setName(name + "_entry");
            } else {
                map.put(block, name + "_label" + blockCounter);
                block.setName(name + "_label" + blockCounter);
                blockCounter++;
            }
        }

        for (IrBasicBlock block : basicBlocks) {
            for (Instruction instruction : block.getInstructions()) {
                if (instruction.getName() != null
                        && !(instruction instanceof CallInstr && instruction.type.isVoidType())) {
                    map.put(instruction, "%" + valueCounter);
                    instruction.setName("%" + valueCounter);
                    valueCounter++;
                }
            }
        }
        return map;
    }

    public HashMap<IrValue, Register> getValueRegisterMap() {
        return valueRegisterMap;
    }

    @Override
    public String toString() {
        if (isBuiltIn) {
            return "";
        } else {
            Map<IrValue, String> nameMap = buildNameMap();
            StringBuilder sb = new StringBuilder();

            sb.append("define dso_local ").append(returnType.toString()).append(" ");
            sb.append("@").append(name).append("(");

            for (int i = 0; i < parameters.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                IrParameter parameter = parameters.get(i);
                sb.append(parameter.getType().toString()).append(" ");
                sb.append(nameMap.get(parameter));
            }
            sb.append(") {\n");
            for (IrBasicBlock block : basicBlocks) {
                sb.append(nameMap.get(block)).append(":\n");
                for (Instruction instruction : block.getInstructions()) {
                    sb.append("\t");
                    sb.append(instruction.toIrString(nameMap)).append("\n");
                }
            }

            sb.append("}");
            return sb.toString();
        }
    }

    public void toMips() {
        if (isBuiltIn()) {
            return;
        }

        MipsBuilder.setCurrentFunction(this);
        Map<IrValue, String> nameMap = buildNameMap();
        new MipsLabel(name);
        // generatePrologue();
        handleParameters();

        for (IrBasicBlock block : basicBlocks) {
            for (Instruction instr : block.getInstructions()) {
                instr.setNameMap(nameMap);
            }
            block.toMips();
        }
    }

    private void generatePrologue() {
        new MipsAlu(MipsAlu.AluType.ADDIU, Register.SP, Register.SP, -4);
        new MipsLsu(MipsLsu.LsuType.SW, Register.RA, Register.SP, 0);
    }

    private void handleParameters() {
        for (int i = 0; i < this.parameters.size(); i++) {
            if (i < 3) {
                MipsBuilder.allocateRegisterForParam(this.parameters.get(i),
                        Register.get(Register.A0.ordinal() + i + 1));
            }
            MipsBuilder.allocateStackForValue(this.parameters.get(i));
        }
    }
}
