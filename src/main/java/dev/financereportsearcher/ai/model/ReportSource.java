package dev.financereportsearcher.ai.model;

import java.util.UUID;

public record ReportSource(int number, String documentId, UUID reportId, String company,
                           String period, int chunk, String text) {}
