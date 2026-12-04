package edu.kuet.classsync.rag.command;

public interface AssistantCommand {

    String type();

    String summary();

    Object before();

    Object after();

    Object payload();

    Object execute();

    void undo();
}
