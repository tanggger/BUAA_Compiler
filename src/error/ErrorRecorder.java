package error;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ErrorRecorder {
    private final List<Error> errors = new ArrayList<>();

    public void addError(int line, ErrorType errorType) {
        this.errors.add(new Error(line, errorType));
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    public List<Error> getErrors() {
        errors.sort(Comparator.comparingInt(Error::lineNumber));
        return errors;
    }
}
