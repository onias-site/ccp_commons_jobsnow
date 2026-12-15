package com.ccp.especifications.db.utils.entity;

import com.ccp.business.CcpBusiness;
import com.ccp.decorators.CcpJsonRepresentation;

/**
 * Step of a procedure of {@code CcpGetEntityId} that deletes a given record from an entity wherever it is, main and twin
 * sides ({@code deleteAnyWhere}), and hands the json of the procedure on unchanged. The record is given apart from the json
 * of the procedure, which carries the records found under {@code _entities}.
 */
public class CcpBusinessDeleteRecordFromEntityAnyWhere implements CcpBusiness {

	/** The entity the record is deleted from. */
	private final CcpEntity entity;

	/** The record (at least its key). */
	private final CcpJsonRepresentation record;

	/**
	 * Names the entity and the record.
	 * @param entity the entity the record is deleted from
	 * @param record the record (at least its key)
	 */
	public CcpBusinessDeleteRecordFromEntityAnyWhere(CcpEntity entity, CcpJsonRepresentation record) {
		this.entity = entity;
		this.record = record;
	}

	/**
	 * Deletes the record from both sides of the entity.
	 * @param json the json of the procedure
	 * @return the same json
	 */
	public CcpJsonRepresentation apply(CcpJsonRepresentation json) {
		this.entity.deleteAnyWhere(this.record);
		return json;
	}
}
