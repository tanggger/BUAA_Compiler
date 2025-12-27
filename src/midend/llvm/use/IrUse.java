package midend.llvm.use;

import midend.llvm.value.IrValue;

public class IrUse {
    private IrUser user;
    private IrValue usedValue;

    public IrUse(IrUser user, IrValue usedValue) {
        this.user = user;
        this.usedValue = usedValue;
    }

    public IrUser getUser() {
        return user;
    }

    public IrValue getUsedValue() {
        return usedValue;
    }

}
