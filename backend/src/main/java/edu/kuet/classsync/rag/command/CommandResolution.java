package edu.kuet.classsync.rag.command;

public record CommandResolution(AssistantCommand command, String clarification) {

    public static CommandResolution command(AssistantCommand command) {
        return new CommandResolution(command, null);
    }

    public static CommandResolution clarify(String question) {
        return new CommandResolution(null, question);
    }
}
