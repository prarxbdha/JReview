package com.prarxbdha.jreview;

import java.time.LocalDateTime;

/** One row of the "reviews" table. */
public record SavedReview(int id, String text, Verdict verdict, LocalDateTime createdAt) {
}
