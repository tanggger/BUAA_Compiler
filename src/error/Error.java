package error;

public record Error(int lineNumber, ErrorType errorType) {
    @Override
    public String toString() {
        return lineNumber + " " + errorType.toString();
    }
}
