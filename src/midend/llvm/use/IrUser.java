package midend.llvm.use;

import midend.llvm.type.IrType;
import midend.llvm.value.IrValue;

import java.util.ArrayList;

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
        // 通知我使用的那些值，我不再使用它们了
        for (IrValue useValue : this.irUseValueList) {
            useValue.deleteUser(this);
        }
        this.irUseValueList.clear();

        // 仅清除使用列表，不要直接修改其他用户的 irUseValueList
        // 原来的代码 irUse.getUser().irUseValueList.remove(this) 是错误的，
        // 会导致其他指令（如 CompareInstr）丢失操作数
        this.irUseList.clear();
    }

    @Override
    public String toString() {
        // TODO
        return null;
    }
}
