package optimize;

import midend.llvm.IrModule;

import java.util.ArrayList;

public class OptimizeManager {
    private static ArrayList<Optimizer> optimizerList;

    public static void init(IrModule irModule) {
        Optimizer.SetIrModule(irModule);
        optimizerList = new ArrayList<>();

        optimizerList.add(new RemoveUnReachCode());
        optimizerList.add(new CfgBuilder());
        optimizerList.add(new RemoveDeadCode());
        optimizerList.add(new CfgBuilder());

        optimizerList.add(new FuncInline());
        optimizerList.add(new RemoveUnReachCode());
        optimizerList.add(new CfgBuilder());
        optimizerList.add(new RemoveDeadCode());
        optimizerList.add(new CfgBuilder());

        optimizerList.add(new MemToReg());
        optimizerList.add(new CfgBuilder());

        optimizerList.add(new RemoveUnReachCode());
        optimizerList.add(new CfgBuilder());
        optimizerList.add(new RemoveDeadCode());
        optimizerList.add(new CfgBuilder());

        for (int i = 0; i < 5; i++) {
            // optimizerList.add(new Ctfe());
            optimizerList.add(new Lvn());
            optimizerList.add(new Gcm());
            optimizerList.add(new RemoveUnReachCode());
            optimizerList.add(new CfgBuilder());
            optimizerList.add(new RemoveDeadCode());
            optimizerList.add(new CfgBuilder());
        }

        optimizerList.add(new ActiveAnalysis());
        optimizerList.add(new AllocateRegister());

        // optimizerList.add(new RemovePhi());
    }

    public static void optimize() {
        for (Optimizer optimizer : optimizerList) {
            optimizer.Optimize();
        }
    }
}
