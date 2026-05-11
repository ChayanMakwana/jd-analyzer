package com.kickoff.jdanalyzer.controller;

import com.kickoff.jdanalyzer.model.AnalyzeRequest;
import com.kickoff.jdanalyzer.model.AnalyzeResponse;
import com.kickoff.jdanalyzer.service.ClaudeService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/*
 * @RequestMapping("/analyze") sets the base URL path for all methods in this class.
 * @PostMapping on the method maps POST /analyze to this handler.
 * Spring Boot's DispatcherServlet routes incoming HTTP requests to the right method
 * by matching HTTP method + URL path.
 */
@RestController
@RequestMapping("/analyze")
public class AnalyzeController {

    /*
     * Constructor injection (vs @Autowired on a field):
     * Spring sees the single constructor and automatically injects ClaudeService.
     * Constructor injection is preferred — it makes dependencies explicit and
     * makes the class easier to unit test (you can pass a mock directly).
     */
    private final ClaudeService claudeService;

    public AnalyzeController(ClaudeService claudeService) {
        this.claudeService = claudeService;
    }

    /*
     * @RequestBody: deserialize the JSON request body into an AnalyzeRequest object.
     * @Valid: run Bean Validation on the deserialized object before this method runs.
     *         If validation fails, Spring returns 400 automatically — this method is never called.
     * ResponseEntity<T>: gives you control over the HTTP status code + body.
     *         ResponseEntity.ok(response) = 200 OK with the response as the JSON body.
     */
    @PostMapping
    public ResponseEntity<AnalyzeResponse> analyze(@Valid @RequestBody AnalyzeRequest request) {
        AnalyzeResponse response = claudeService.analyze(request.text());
        return ResponseEntity.ok(response);
    }
}
