package com.ccp.especifications.db.utils.entity;

import com.ccp.business.CcpBusiness;
import com.ccp.decorators.CcpJsonRepresentation;

/**
 * Step of a procedure of {@code CcpGetEntityId} that deletes from an entity, wherever it is (main and twin sides,
 * {@code deleteAnyWhere}), the record the procedure found in one of its sides. The delete goes through the entity, with
 * the key as the caller gives it (readable, as any caller of the entity does), so every decorator and side effect of the
 * entity runs: the groups of {@code jn_grouper} it leaves, the purge of its history, the messages of its after delete.
 * <p>
 * An entity with a twin declares one step per side; the step of the twin side does nothing when the main side was also
 * found (under {@code _entities}), so the delete, and its side effects, runs once. Hands the json of the procedure on
 * unchanged.
 */
public class CcpBusinessDeleteFoundRecordFromEntityAnyWhere implements CcpBusiness {

	/** The entity (main side) the record is deleted from. */
	private final CcpEntity entity;

	/** The side the procedure found the record in: the entity itself or its twin. */
	private final CcpEntity sideFoundIn;

	/** The key of the record, as the callers of the entity give it. */
	private final CcpJsonRepresentation key;

	/**
	 * Names the entity, the side the record was found in and its key.
	 * @param entity the entity (main side) the record is deleted from
	 * @param sideFoundIn the side the procedure found the record in: the entity itself or its twin
	 * @param key the key of the record, as the callers of the entity give it
	 */
	public CcpBusinessDeleteFoundRecordFromEntityAnyWhere(CcpEntity entity, CcpEntity sideFoundIn, CcpJsonRepresentation key) {
		this.entity = entity;
		this.sideFoundIn = sideFoundIn;
		this.key = key;
	}

	/**
	 * Deletes the record from both sides of the entity, once.
	 * @param jsonWithTheStoredRecords the json of the procedure, holding the records found under {@code _entities}
	 * @return the same json
	 */
	public CcpJsonRepresentation apply(CcpJsonRepresentation jsonWithTheStoredRecords) {
		boolean foundInTheTwin = this.sideFoundIn != this.entity;
		CcpJsonRepresentation storedRecords = jsonWithTheStoredRecords.getInnerJson(CcpEntity.JsonFieldNames._entities);
		boolean mainSideAlsoFound = storedRecords.containsField(this.entity);
		boolean deletedByTheStepOfTheMainSide = foundInTheTwin && mainSideAlsoFound;
		if(deletedByTheStepOfTheMainSide) {
			return jsonWithTheStoredRecords;
		}
		this.entity.deleteAnyWhere(this.key);
		return jsonWithTheStoredRecords;
	}
}
