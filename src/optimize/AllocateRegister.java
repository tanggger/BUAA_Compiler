package optimize;

import midend.llvm.value.IrFunction;

public class AllocateRegister extends Optimizer {
    @Override
    public void Optimize() {
        for (IrFunction irFunction : irModule.getFunctionList()) {
            if (irFunction.isBuiltIn()) {
                continue;
            }
            RegisterAllocator allocator = new RegisterAllocator(irFunction);
            allocator.allocate(irFunction.getBasicBlocks().get(0));
        }
    }
}
