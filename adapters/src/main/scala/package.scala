package org.aulune.recepto.adapters


import org.aulune.commons.errors.ErrorDetails
import org.aulune.commons.errors.ErrorResponse
import org.aulune.commons.errors.ErrorStatus


/** Error domain shared by all `recepto` service error responses. */
private[adapters] val Domain = "org.aulune.recepto"


/** An unexpected, uncaught error occurred. */
private[adapters] val Internal: ErrorResponse = ErrorResponse(
  status = ErrorStatus.Internal,
  message = "Internal error.",
  details = ErrorDetails(),
)


/** A missing, invalid, or expired token was given. */
private[adapters] val Unauthenticated: ErrorResponse = ErrorResponse(
  status = ErrorStatus.Unauthenticated,
  message = "Given token is missing, invalid, or expired.",
  details = ErrorDetails(),
)
