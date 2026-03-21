package com.n8nproxy.dto;

public class N8nResponse {
    private String message;
    private boolean success;
    private String error;

    public N8nResponse() {
        this.success = true;
    }

    public N8nResponse(String message) {
        this.message = message;
        this.success = true;
    }

    public N8nResponse(String message, boolean success, String error) {
        this.message = message;
        this.success = success;
        this.error = error;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }
}