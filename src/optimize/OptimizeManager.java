package optimize;

import midend.llvm.IrModule;

import java.util.ArrayList;

/**
 * 优化调度管理器 (Optimize Manager)
 * 核心任务：根据各优化 Pass 的依赖关系和增益特性，编排一个高效的流水线。
 *
 * 优化编排逻辑设计：
 * 1. 预处理清理：先剔除明显的不可达代码和死代码，减轻后续重型优化的负担。
 * 2. 规模扩张与收敛：函数内联将代码量迅速扩大，通过随后的清理将其收敛。
 * 3. SSA 构造 (MemToReg)：所有高级数据流优化的前置条件。
 * 4. 核心迭代圈 (The Optimization Loop)：CTFE -> LVN -> GCM 的组合可以反复挖掘常量和冗余。
 * 5. 后端收割：寄存器分配作为最后的生产力转换步。
 */
public class OptimizeManager {
    // 维护一个有序的优化 Pass 序列
    private static ArrayList<Optimizer> optimizerList;

    public static void init(IrModule irModule) {
        Optimizer.SetIrModule(irModule);
        optimizerList = new ArrayList<>();

        // --- 第一阶段：初始环境预热 ---
        // 刚生成的 IR 可能含有前端遗留的冗余块，先通一遍基础清理
        optimizerList.add(new RemoveUnReachCode());
        optimizerList.add(new CfgBuilder());
        optimizerList.add(new RemoveDeadCode());
        optimizerList.add(new CfgBuilder());

        // --- 第二阶段：函数内联与规模化 ---
        // 内联会消除函数调用开销，并开启跨函数的常量传播机会
        optimizerList.add(new FuncInline());
        // 内联后会产生大量冗余的 return 块和死代码，必须立刻清理
        optimizerList.add(new RemoveUnReachCode());
        optimizerList.add(new CfgBuilder());
        optimizerList.add(new RemoveDeadCode());
        optimizerList.add(new CfgBuilder());

        // --- 第三阶段：SSA 构造 (MemToReg) ---
        // 将局部变量提升为虚拟寄存器。这是后续 GVN、GCM 等全局优化的命脉。
        // SSA 形式简化了 def-use 链，使得值分析变得极速且准确。
        optimizerList.add(new MemToReg());
        optimizerList.add(new CfgBuilder());

        // 构造 SSA 后，原本隐藏在内存里的数据流暴露出来，会产生新的死代码
        optimizerList.add(new RemoveUnReachCode());
        optimizerList.add(new CfgBuilder());
        optimizerList.add(new RemoveDeadCode());
        optimizerList.add(new CfgBuilder());

        // --- 第四阶段：核心迭代优化圈 (Fixed-point Seeking) ---
        // 为什么需要迭代 5 次？
        // 因为：CTFE -> 常量折叠 -> 死块发现 -> 死代码删除 -> 可能暴露出更简单的函数体或数据流
        // 这是一个循环驱动的过程，通常 3-5 次即可达到大部分性能收敛。
        for (int i = 0; i < 5; i++) {
            // 1. CTFE：编译期执行，将复杂计算直接收缩为常量
            optimizerList.add(new Ctfe());
            // 2. LVN/GVN：合并相同的计算，识别代数恒等式
            optimizerList.add(new Lvn());
            // 3. GCM/LICM：将指令从循环中外提，或放置到频率更低的地方
            optimizerList.add(new Gcm());

            // 每轮迭代后的“环境清扫”，确保下一轮面对的是最精致的代码
            optimizerList.add(new RemoveUnReachCode());
            optimizerList.add(new CfgBuilder());
            optimizerList.add(new RemoveDeadCode());
            optimizerList.add(new CfgBuilder());
        }

        // --- 第五阶段：寄存器分配准备 ---
        optimizerList.add(new ActiveAnalysis()); // 计算活跃变量映射
        optimizerList.add(new AllocateRegister()); // 执行支配树全局寄存器分配

        // optimizerList.add(new RemovePhi()); // 传统上在此处，但目前可能由后端自行处理
    }

    /**
     * 顺序触发所有已注册的优化 Pass。
     */
    public static void optimize() {
        for (Optimizer optimizer : optimizerList) {
            optimizer.Optimize();
        }
    }
}

/*
 * -----------------------------------------------------------------------------
 * -------------
 * 期末上机备考：优化流水线编排 (Optimization Pipeline) 实现原理与策略
 * -----------------------------------------------------------------------------
 * -------------
 * 【核心原理】：
 * 编译器优化不是杂乱章的叠加，而是具有“协同效应”的有序链条。某些 Pass 的运行会为另一些
 * Pass 创造“二次优化机会”。
 *
 * 【Pass 排序策略解析】：
 * 1. 为什么先做 RemoveUnReachCode / RemoveDeadCode？
 * - 减枝策略：减少后续复杂分析需要扫描的节点数，提高编译效率。
 * - 规范化：消除多余的跳转和不可达逻辑，使得 CFG 结构更纯净。
 *
 * 2. 为什么 FuncInline 放前面？
 * - 内联是“大炮”，它能直接打破函数边界，将局部优化（如 GVN）变成全局优化。
 * - 只有内联后，跨函数的常量传递才能被 CTFE 和 LVN 捕捉到。
 *
 * 3. 为什么 MemToReg 是分水岭？
 * - 它是进入 SSA 世界的门票。没有它，变量都在内存（alloca/store）里，LVN 动不了；
 * 有了它，变量都在寄存器里，数据依赖一目了然。
 *
 * 4. 为什么要反复迭代 (The Fixed-point loop)？
 * - CTFE 产生常量 -> 常量驱动分支删除 (RemoveUnReachCode) -> 代码结构变化 ->
 * 可能暴露出新的 LVN 合并机会 -> 可能会使某些以前不稳定的计算外提到循环外 (GCM)。
 * - 这种协同效应相互锁死，必须多次循环才能彻底榨干优化潜力。
 *
 * 5. 为什么 CfgBuilder 穿插在所有地方？
 * - 维护一致性：任何删块、并块的操作都会破坏 CFG 或支配树。为了保证后续 Pass 使用的
 * 前驱/后继/支配关系是正确的，必须在每个关键修改后手动重建 CFG 信息。
 * -----------------------------------------------------------------------------
 * -------------
 */
