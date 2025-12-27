package backend.mips.assembly.fake;

import backend.mips.Register;

public class MarsMove extends MipsMars {
    private Register dst;
    private Register src;

    public MarsMove(Register dst, Register src) {
        this.dst = dst;
        this.src = src;
    }

    public Register getDst() {
        return dst;
    }

    public Register getSrc() {
        return src;
    }

    public void setDst(Register dst) {
        this.dst = dst;
    }

    public void setSrc(Register src) {
        this.src = src;
    }

    @Override
    public String toString() {
        return (this.dst == this.src ? "# " : "") +
                "move " + this.dst + " " + this.src;
    }
}
