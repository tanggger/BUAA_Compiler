package midend.llvm.use;

import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

import java.util.ArrayList;
import java.util.List;

public class IrUser extends IrValue {
    protected ArrayList<IrValue> irUseValueList;

    public IrUser(IrType type, String name) {
        super(type, name);
        this.irUseValueList = new ArrayList<>();
    }

    public void addUseValue(IrValue value) {
        this.irUseValueList.add(value);
        if (value != null) {
            value.addUse(new IrUse(this, value));
        }
    }

    public IrValue getUseValue(int index) {
        return irUseValueList.get(index);
    }

    public int getUseValueCount() {
        return irUseValueList.size();
    }

    public ArrayList<IrValue> getUseValueList() {
        return irUseValueList;
    }

    public void modifyValue(IrValue oldValue, IrValue newValue) {
        int index = this.irUseValueList.indexOf(oldValue);
        this.irUseValueList.set(index, newValue);
    }

    public void removeAllValueUse() {
        for (IrValue useValue : this.irUseValueList) {
            useValue.deleteUser(this);
        }
        this.irUseValueList.clear();

        for (IrUse irUse : this.irUseList) {
            irUse.getUser().irUseValueList.remove(this);
        }
        this.irUseList.clear();
    }

    @Override
    public String toString() {
        // TODO
        return null;
    }
}
