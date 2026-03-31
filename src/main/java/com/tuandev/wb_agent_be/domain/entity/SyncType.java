package com.tuandev.wb_agent_be.domain.entity;

public enum SyncType {
    CARDS("cards"),
    STOCKS("stocks"),
    ANALYTICS("analytics");

    private final String syncName;

    SyncType(String syncName) {
        this.syncName = syncName;
    }

    public String syncName() {
        return syncName;
    }

    public static SyncType fromSyncName(String syncName) {
        for (SyncType value : values()) {
            if (value.syncName.equalsIgnoreCase(syncName)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown sync type: " + syncName);
    }
}
