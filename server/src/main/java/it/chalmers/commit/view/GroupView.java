package it.chalmers.commit.view;

/** The JSON shape of a group a user is in, and their post there. */
public record GroupView(String name, String superGroup, String post) {}
