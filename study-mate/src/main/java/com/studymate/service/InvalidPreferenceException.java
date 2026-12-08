package com.studymate.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Thrown by {@link PreferenceService} when a preference value breaks a validation rule.
 *
 * <p>It is an {@link IllegalArgumentException}, so POST /api/ keeps answering 400 through its
 * existing catch block. PUT /api/{id} has no such catch block; there, {@code @ResponseStatus}
 * makes Spring answer 400 instead of 500 without any change to {@code ApiController}.
 *
 * <p>AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah.
 */
@ResponseStatus(HttpStatus.BAD_REQUEST)
public class InvalidPreferenceException extends IllegalArgumentException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception with a message naming the broken rule.
   *
   * @param message which value is invalid and why
   */
  public InvalidPreferenceException(String message) {
    super(message);
  }
}
