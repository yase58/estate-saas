package tr.com.yavuzduran.voice;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

interface VoiceNoteRepository extends JpaRepository<VoiceNote, UUID> {

	List<VoiceNote> findBySubjectTypeAndSubjectIdOrderByCreatedAtDesc(SubjectType type, UUID subjectId);

	List<VoiceNote> findByAudioPathNotNullAndCreatedAtBeforeOrderByCreatedAt(Instant cutoff, Limit limit);

}
