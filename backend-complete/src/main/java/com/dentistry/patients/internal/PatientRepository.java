package com.dentistry.patients.internal;

import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PatientRepository extends JpaRepository<Patient, Long> {

    List<Patient> findAllByOrderByIdDesc(Limit limit);

    /**
     * {@code locate} finds the text anywhere in the name, and has no special characters such as % that would need care.
     * With a 2 in front, 010… also reads as 2010…: the same number with Egypt's country code, typed without the plus.
     */
    @Query("""
            select p from Patient p
            where (:name <> '' and locate(:name, p.nameSearch) > 0)
               or (:phone <> '' and locate(:phone, concat('2', p.phoneSearch)) > 0)
            order by p.id desc""")
    List<Patient> search(String name, String phone, Limit limit);
}
