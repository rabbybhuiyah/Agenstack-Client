package com.webry.agentstack.Models;

public class SmsModel {
    private int id;
    private int device_id;
    private String sim;
    private String number;
    private String sms;
    private int status;
    private String date;

    // Constructor
    public SmsModel(int id, int device_id, String sim, String number, String sms, int status, String date) {
        this.id = id;
        this.device_id = device_id;
        this.sim = sim;
        this.number = number;
        this.sms = sms;
        this.status = status;
        this.date = date;
    }

    // Getters
    public int getId() {
        return id;
    }

    public String getSim() {
        return sim;
    }

    public String getNumber() {
        return number;
    }

    public String getSms() {
        return sms;
    }

    public int getStatus() {
        return status;
    }

    public String getDate() {
        return date;
    }
}
