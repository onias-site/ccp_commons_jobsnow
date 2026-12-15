package com.ccp.service;

import com.ccp.business.CcpBusiness;

/**
 * Specialization of {@code CcpBusiness} for services exposed to the outside (e.g. REST endpoints). It makes the name
 * and the validation class mandatory; the entry point of the endpoints, {@code executeFromTheEndpoint(Map)}, is the one of
 * {@code CcpBusiness}. A service exists only when it orchestrates or has logic of its own: an endpoint whose service would
 * only delegate to a business calls the business directly (since 2026-12-14).
 */
public interface CcpService extends CcpBusiness {

	/**
	 * Returns the class holding the validation annotations of the input JSON of this service.
	 * @return the validation class
	 */
	Class<?> getJsonValidationClass();

	/**
	 * Returns the identifier of the service, used in logs and validation messages.
	 * @return the service name
	 */
	String name();
}
