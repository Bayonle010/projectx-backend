package com.project_x.listing.repository;

/** Shared JPQL selection and joins for scalar property-card projections. */
public final class PropertyCardQuery {
    public static final String FIELDS = """
            l.id AS id, l.friendlyId AS friendlyId,
            l.relationshipType AS relationshipType,
            t.id AS propertyTypeId, t.name AS propertyTypeName,
            l.bedroomCount AS bedroomCount, l.bathroomCount AS bathroomCount,
            l.toiletCount AS toiletCount,
            s.id AS stateId, s.name AS stateName,
            a.id AS lgaId, a.name AS lgaName,
            l.neighbourhood AS neighbourhood, l.rentAmount AS rentAmount,
            l.rentPaymentFrequency AS rentPaymentFrequency,
            o.id AS ownerId, o.firstname AS ownerFirstName,
            o.lastname AS ownerLastName, o.avatar AS ownerAvatar,
            l.createdAt AS createdAt
            """;

    public static final String JOINS = """
            LEFT JOIN l.propertyType t
            LEFT JOIN l.state s
            LEFT JOIN l.lga a
            LEFT JOIN l.owner o
            """;

    private PropertyCardQuery() {
    }
}
