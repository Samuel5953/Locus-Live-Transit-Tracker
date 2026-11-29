package com.smartbus.server.eta.application;

public interface EtaStrategy {

    EtaEstimate estimate(EtaQuery query);
}
