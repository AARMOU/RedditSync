package com.resync.app.net.publiccomments;

import com.android.volley.VolleyError;

/** Diagnostic error that distinguishes the legacy API from public-page loading. */
public final class PublicCommentsError extends VolleyError {
    public PublicCommentsError(String message) { super(message); }
}
