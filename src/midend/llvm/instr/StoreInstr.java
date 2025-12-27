package midend.llvm.instr;

import backend.mips.Register;
import backend.mips.assembly.MipsLsu;
import midend.llvm.type.IrBaseType;
import midend.llvm.value.IrValue;

import java.util.Map;

/**
 * store <ty> <value>, <ty>* <pointer>
 */
public class StoreInstr extends Instruction {
    public StoreInstr(IrValue value, IrValue ptr, String name) {
        super(IrBaseType.VOID, InstrType.STORE, name);
        addUseValue(value);
        addUseValue(ptr);
    }

    public IrValue getValue() {
        return getUseValue(0);
    }

    public IrValue getPointer() {
        return getUseValue(1);
    }

    @Override
    public boolean defValue() {
        return false;
    }

    @Override
    public String toIrString(Map<IrValue, String> nameMap) {
        IrValue value = getValue();
        IrValue ptr = getPointer();

        String valueName = nameMap.getOrDefault(value, value.getName());
        String ptrName = nameMap.getOrDefault(ptr, ptr.getName());

        return "store " + value.getType().toString() + " " + valueName +
                ", " + ptr.getType().toString() + " " + ptrName;
    }

    @Override
    public void toMips() {
        super.toMips();

        IrValue value = this.getValue();
        IrValue address = this.getPointer();

        Register valueReg = this.getRegisterOrK0(value);
        Register addrReg = this.getRegisterOrK1(address);

        this.loadValueToRegister(value, valueReg);
        this.loadValueToRegister(address, addrReg);

        new MipsLsu(MipsLsu.LsuType.SW, valueReg, addrReg, 0);
    }
}
