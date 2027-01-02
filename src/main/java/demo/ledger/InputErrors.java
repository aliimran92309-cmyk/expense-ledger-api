package demo.ledger;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
class InputErrors {
    record Failure(String code, List<String> fields) {}

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Failure invalid(MethodArgumentNotValidException error) {
        return new Failure("INVALID_FIELDS", error.getFieldErrors().stream()
            .map(field -> field.getField()).distinct().sorted().toList());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Failure unreadable() {
        return new Failure("INVALID_BODY", List.of());
    }

    @ExceptionHandler({LedgerController.BadFilter.class, org.springframework.beans.BeanInstantiationException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Failure filter() {
        return new Failure("INVALID_FILTER", List.of());
    }
}
