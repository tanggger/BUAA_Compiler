package midend.llvm.value;

import midend.llvm.type.IrType;
import midend.llvm.use.IrUse;
import midend.llvm.use.IrUser;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Collectors;

public class IrValue {
    protected IrType type;
    protected String name;
    protected List<IrUse> irUseList;

    public IrValue(IrType type, String name) {
        this.type = type;
        this.name = name;
        this.irUseList = new ArrayList<>();
    }

    public IrType getType() {
        return type;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<IrUse> getUseList() {
        return irUseList;
    }

    public void addUse(IrUse irUse) {
        irUseList.add(irUse);
    }

    public void deleteUser(IrUser user) {
        Iterator<IrUse> iterator = this.irUseList.iterator();
        while (iterator.hasNext()) {
            IrUse irUse = iterator.next();
            if (irUse.getUser() == user) {
                iterator.remove();
                return;
            }
        }
    }

    public void modifyAllUsersToNewValue(IrValue newValue) {
        ArrayList<IrUser> userList = this.irUseList.stream().map(IrUse::getUser).
                collect(Collectors.toCollection(ArrayList::new));
        for (IrUser user : userList) {
            user.modifyValue(this, newValue);
            this.deleteUser(user);
            newValue.addUse(new IrUse(user, newValue));
        }
    }

    @Override
    public String toString() {
        return this.name;
    }

    public void toMips() {

    }
}
