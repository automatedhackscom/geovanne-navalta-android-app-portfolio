package com.geo.countdown;

/** Non-Android presentation rules, shared by task cards and details. */
final class TaskPresentation {
    private TaskPresentation(){}
    static String statusLabel(String status){
        switch(status){
            case "SAVED":return "SAVED · Not started";
            case "RUNNING":return "RUNNING";
            case "PAUSED":return "PAUSED";
            case "COMPLETED":return "COMPLETED";
            case "STOPPED":return "STOPPED";
            default:return status;
        }
    }
}
