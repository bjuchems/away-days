package org.awaydays.generaldataservice.service;

import java.io.IOException;

public interface SetupStep {
    String name();

    void execute() throws IOException;
}
