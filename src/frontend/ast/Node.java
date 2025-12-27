package frontend.ast;


public abstract class Node {
    public int calculate() {
        throw new UnsupportedOperationException(
                "calculate() not implemented for " + this.getClass().getSimpleName()
        );
    }
    public abstract void visit();
}
