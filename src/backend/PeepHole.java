package backend;

import backend.mips.MipsModule;
import backend.mips.Register;
import backend.mips.assembly.*;
import backend.mips.assembly.fake.MarsMove;

import java.util.ArrayList;
import java.util.HashSet;

public class PeepHole {
    private final MipsModule mipsModule;
    private final ArrayList<MipsAssembly> textSegment;

    public PeepHole(MipsModule mipsModule) {
        this.mipsModule = mipsModule;
        this.textSegment = this.mipsModule.getTextSegment();
    }

    public void peep() {
        boolean finished = false;
        while (!finished) {
            finished = true;
            finished &= this.peepContinueSW();
            finished &= this.peepContinueMove();
            finished &= this.peepLoadStore();
            finished &= this.peepLoadAfterStore();
            finished &= this.peepRedundantMove();
            finished &= this.peepUselessJump();
        }
    }

    /**
     * 删除连续 Store 到同一地址的冗余操作
     * sw $t1, 0($sp)
     * sw $t2, 0($sp)  → 删除第一条 sw
     */
    private boolean peepContinueSW() {
        boolean finished = true;
        HashSet<MipsAssembly> removeSet = new HashSet<>();
        for (int i = 0; i <= this.textSegment.size() - 1; i++) {
            MipsAssembly nowInstr = this.textSegment.get(i);
            if (nowInstr instanceof MipsLsu nowLsu && nowLsu.IsStoreType()) {
                if (i == 0) {
                    continue;
                }
                MipsAssembly lastInstr = this.textSegment.get(i - 1);
                if (lastInstr instanceof MipsLsu lastLsu && lastLsu.IsStoreType()) {
                    if (nowLsu.getTarget().equals(lastLsu.getTarget())) {
                        removeSet.add(lastInstr);
                        finished = false;
                    }
                }
            }
        }
        for (MipsAssembly nowInstr : removeSet) {
            this.textSegment.remove(nowInstr);
        }
        return finished;
    }

    /**
     * 优化连续的 Move 指令链
     * move $a, $b; move $c, $a → move $a, $b; move $c, $b
     */
    private boolean peepContinueMove() {
        boolean finished = true;

        for (int i = 1; i <= this.textSegment.size() - 1; i++) {
            MipsAssembly nowInstr = this.textSegment.get(i);
            MipsAssembly prevInstr = this.textSegment.get(i - 1);

            if (nowInstr instanceof MarsMove nowMove && prevInstr instanceof MarsMove prevMove) {
                // move $a, $b; move $c, $a → move $a, $b; move $c, $b
                // 条件：第二条的 src 等于第一条的 dst，且第二条不是自己移动到自己
                if (nowMove.getSrc().equals(prevMove.getDst()) 
                    && !nowMove.getDst().equals(nowMove.getSrc())) {
                    nowMove.setSrc(prevMove.getSrc());
                    finished = false;
                }
            }
        }
        return finished;
    }

    /**
     * 删除 Load 后立即 Store 到同一地址的冗余操作
     * lw $t, offset($base)
     * sw $t, offset($base)  → 删除 sw
     */
    private boolean peepLoadStore() {
        boolean finished = true;
        HashSet<MipsAssembly> removeSet = new HashSet<>();

        for (int i = 1; i <= this.textSegment.size() - 1; i++) {
            MipsAssembly nowInstr = this.textSegment.get(i);
            MipsAssembly prevInstr = this.textSegment.get(i - 1);

            if (nowInstr instanceof MipsLsu nowLsu && nowLsu.IsStoreType()
            && prevInstr instanceof MipsLsu prevLsu && !prevLsu.IsStoreType()) {
                Register nowReg = nowLsu.getRd();
                Register prevReg = prevLsu.getRd();

                if (nowReg.equals(prevReg) && nowLsu.getTarget().equals(prevLsu.getTarget())) {
                    removeSet.add(nowInstr);
                    finished = false;
                }
            }
        }
        for (MipsAssembly nowInstr : removeSet) {
            this.textSegment.remove(nowInstr);
        }
        return finished;
    }

    /**
     * Store 后 Load 同一地址 → 用 move 替换 Load (节省 3 周期 MEM)
     * sw $t1, offset($base)
     * lw $t2, offset($base)  → move $t2, $t1
     */
    private boolean peepLoadAfterStore() {
        boolean finished = true;

        for (int i = 1; i < this.textSegment.size(); i++) {
            MipsAssembly nowInstr = this.textSegment.get(i);
            MipsAssembly prevInstr = this.textSegment.get(i - 1);

            if (nowInstr instanceof MipsLsu nowLsu && !nowLsu.IsStoreType()
             && prevInstr instanceof MipsLsu prevLsu && prevLsu.IsStoreType()) {
                if (nowLsu.getTarget().equals(prevLsu.getTarget())) {
                    Register loadReg = nowLsu.getRd();
                    Register storeReg = prevLsu.getRd();
                    
                    // 替换 lw 为 move
                    this.textSegment.set(i, new MarsMove(loadReg, storeReg));
                    finished = false;
                }
            }
        }
        return finished;
    }

    /**
     * 删除冗余的 Move 指令
     * move $t, $t → 删除 (自己移动到自己)
     */
    private boolean peepRedundantMove() {
        boolean finished = true;
        HashSet<MipsAssembly> removeSet = new HashSet<>();

        for (int i = 0; i < this.textSegment.size(); i++) {
            MipsAssembly instr = this.textSegment.get(i);
            if (instr instanceof MarsMove move) {
                if (move.getDst().equals(move.getSrc())) {
                    removeSet.add(instr);
                    finished = false;
                }
            }
        }
        
        for (MipsAssembly nowInstr : removeSet) {
            this.textSegment.remove(nowInstr);
        }
        return finished;
    }

    /**
     * 删除无用的跳转 (节省 2 周期 JUMP)
     * j label
     * label:     → 删除 j 指令
     */
    private boolean peepUselessJump() {
        boolean finished = true;
        HashSet<MipsAssembly> removeSet = new HashSet<>();

        for (int i = 0; i < this.textSegment.size() - 1; i++) {
            MipsAssembly nowInstr = this.textSegment.get(i);
            MipsAssembly nextInstr = this.textSegment.get(i + 1);

            if (nowInstr instanceof MipsJump jump && jump.getJumpType() == MipsJump.JumpType.J) {
                if (nextInstr instanceof MipsLabel label) {
                    String jumpTarget = jump.getTargetLabel();
                    String labelName = label.getLabel();
                    
                    if (jumpTarget != null && jumpTarget.equals(labelName)) {
                        removeSet.add(nowInstr);
                        finished = false;
                    }
                }
            }
        }

        for (MipsAssembly nowInstr : removeSet) {
            this.textSegment.remove(nowInstr);
        }
        return finished;
    }
}
