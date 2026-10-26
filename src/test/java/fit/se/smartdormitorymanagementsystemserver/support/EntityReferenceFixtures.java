package fit.se.smartdormitorymanagementsystemserver.support;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;

/** ID-only objects for unit tests. Real Hibernate proxy behavior is tested separately. */
public final class EntityReferenceFixtures {
    private EntityReferenceFixtures() {}

    public static <T> T reference(Class<T> type, Object id) {
        if (id == null) return null;
        try {
            T entity = type.getDeclaredConstructor().newInstance();
            type.getMethod("setId", id instanceof Long ? Long.class : String.class).invoke(entity, id);
            return entity;
        } catch (ReflectiveOperationException error) {
            throw new IllegalArgumentException("Cannot create test reference for " + type.getName(), error);
        }
    }

    public static EntityReferenceResolver resolver() {
        return new EntityReferenceResolver(null) {
            @Override
            public <T> T reference(Class<T> type, Object id) {
                return EntityReferenceFixtures.reference(type, id);
            }
        };
    }
}
