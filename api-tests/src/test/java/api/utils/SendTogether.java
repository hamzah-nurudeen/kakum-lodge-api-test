package api.utils;

import io.restassured.response.Response;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Sends the same request ten times at once, using ten threads, and returns the ten answers. */
public class SendTogether {

    public static List<Response> tenTimes(Callable<Response> request) throws Exception {
        List<Response> answers = new ArrayList<>();
        try (ExecutorService threads = Executors.newFixedThreadPool(10)) {
            for (Future<Response> answer : threads.invokeAll(Collections.nCopies(10, request))) {
                answers.add(answer.get());
            }
        }
        return answers;
    }
}
