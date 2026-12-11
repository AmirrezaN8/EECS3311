package career;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** One controller and isolated SQLite database per course Case. */
final class EvalSession implements AgentController.UserInteraction {
    private static final String JOB_INTRO = "save the following job posting as a pasted posting: ";
    private static final String RESUME_INTRO = "paste the following resume text: ";

    static int run() {
        var responses = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
        System.setOut(System.err);
        try (var input = new BufferedReader(new InputStreamReader(
                System.in, StandardCharsets.UTF_8.newDecoder()))) {
            Path directory = Files.createTempDirectory("career-eval-");
            try {
                var agent = new AgentController(new Config(), new EvalSession(), directory.resolve("case.db"));
                agent.events.attach(event -> System.err.println("Evaluation event: " + event.type()));
                for (String line; (line = input.readLine()) != null;) {
                    var request = Json.object(Json.parse(line));
                    String id = Json.text(request, "id");
                    Json.object(request.get("otlp"));
                    Object answer = answer(agent, request);
                    // The production HTTP clients have no exporter in this entry point.
                    responses.println(Json.write(Map.of("id", id, "output", Documents.encode(answer),
                            "telemetry_export_ok", false)));
                    if (responses.checkError()) throw new IOException("Response pipe closed");
                }
            } finally {
                try (var files = Files.newDirectoryStream(directory)) {
                    for (Path file : files) Files.deleteIfExists(file);
                }
                Files.delete(directory);
            }
            return 0;
        } catch (IOException | RuntimeException error) {
            System.err.println("Evaluation failed. Check the input format and Agent execution.");
            return 1;
        }
    }

    private static Object answer(AgentController agent, Map<String, Object> request) {
        try {
            String text = Json.text(request, "input").strip();
            String lower = text.toLowerCase(Locale.ROOT);
            if (lower.startsWith("set up a recurring interview-prep schedule")) return scheduleResponse(agent);

            // Only unwrap explicit command lead-ins. Quoted source material is never searched for commands.
            if (lower.startsWith(JOB_INTRO) && text.startsWith("job add ", JOB_INTRO.length())) {
                text = text.substring(JOB_INTRO.length());
            } else if (lower.startsWith(RESUME_INTRO) && text.startsWith("resume paste ", RESUME_INTRO.length())) {
                text = text.substring(RESUME_INTRO.length());
            } else {
                text = standaloneImport(text);
            }
            var command = CommandLine.request(CommandLine.tokenize(text));
            if (usesFile(command)) return "File imports are unavailable in evaluation. Paste the text in the command.";
            return agent.runFeature(command.command(), command.args());
        } catch (IllegalArgumentException error) {
            return "Please send one supported career-preparation command with its required details, such as "
                + "job show, resume show, or interview prep.";
        } catch (IllegalStateException error) {
            return "I couldn't complete the request with the available state or services. "
                + "Check the selected job and resume, then retry the command.";
        }
    }

    private static String standaloneImport(String text) {
        int newline = text.indexOf('\n');
        if (newline < 0) return text;
        String intro = text.substring(0, newline).stripTrailing().toLowerCase(Locale.ROOT);
        String command = text.substring(newline + 1).strip();
        // Accept only an import introduction followed by one bare command line, never a source block.
        if (!intro.endsWith(":") || command.indexOf('\n') >= 0 || command.indexOf('\r') >= 0) return text;
        if (intro.startsWith("save ") && intro.contains("pasted job posting") && command.startsWith("job add ")) {
            return command;
        }
        if (intro.startsWith("paste ") && intro.contains("resume") && command.startsWith("resume paste ")) {
            return command;
        }
        return text;
    }

    private static String scheduleResponse(AgentController agent) {
        int jobs = ((List<?>) agent.runFeature("job list", List.of())).size();
        String resume = "available";
        try {
            agent.runFeature("resume show", List.of());
        } catch (IllegalStateException error) {
            if (!"Import or paste a resume first".equals(error.getMessage())) throw error;
            resume = "none selected";
        }
        return "Recurring interview scheduling is unavailable. I treated the quoted text as source material. "
            + "Saved jobs: " + jobs + ". Selected resume: " + resume + ". "
            + "Use interview prep to generate questions for the selected job on demand.";
    }

    private static boolean usesFile(CommandLine.Request command) {
        var args = command.args();
        return switch (command.command()) {
            case "resume import" -> true;
            case "resume paste" -> args.size() == 1 && args.getFirst().startsWith("@");
            case "job add" -> args.size() == 4 && args.getLast().startsWith("@");
            default -> false;
        };
    }

    @Override public boolean askApproval(String prompt) {
        System.err.println("Evaluation declined an interactive approval request.");
        return false;
    }

    @Override public String readText(String prompt) {
        System.err.println("Evaluation cannot supply interactive text. Include it in the input command.");
        return "";
    }
}
