package com.castles.seudensdocuments.aplication.core.service;

import com.castles.seudensdocuments.aplication.core.dao.*;
import com.castles.seudensdocuments.aplication.core.dto.StudentPageResponse;
import com.castles.seudensdocuments.aplication.core.dto.StudentRequestDto;
import com.castles.seudensdocuments.aplication.core.dto.StudentResponseDto;
import com.castles.seudensdocuments.aplication.core.dto.StudentResponseWithoutAvatar;
import com.castles.seudensdocuments.aplication.core.dto.csv.CsvRowError;
import com.castles.seudensdocuments.aplication.core.dto.csv.CsvUploadResponse;
import com.castles.seudensdocuments.aplication.core.dto.csv.StudentCsvDto;
import com.castles.seudensdocuments.aplication.core.mapper.PassportMapper;
import com.castles.seudensdocuments.aplication.core.mapper.StudentMapper;
import com.castles.seudensdocuments.aplication.core.mapper.TranscriptMapper;
import com.castles.seudensdocuments.aplication.core.mapper.csv.StudentCsvMapper;
import com.castles.seudensdocuments.aplication.core.model.Passport;
import com.castles.seudensdocuments.aplication.core.model.Student;
import com.castles.seudensdocuments.aplication.core.model.Transcript;
import com.lowagie.text.pdf.*;
import com.opencsv.bean.CsvToBean;
import com.opencsv.bean.CsvToBeanBuilder;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
//import lombok.Value;
import net.datafaker.Faker;
import org.apache.commons.io.output.ByteArrayOutputStream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.beans.factory.annotation.Value;
import com.lowagie.text.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;


@Service
@RequiredArgsConstructor
public class StudentService {

    private final StudentRepository studentRepository;
    private final PassportRepository passportRepository;
    private final TranscriptRepository transcriptRepository;
    private final StudentMapper studentMapper;
    private final PassportMapper passportMapper;
    private final TranscriptMapper transcriptMapper;
    private final StudentCsvMapper studentCsvMapper;
    private static final long MAX_AVATAR_SIZE = 5*1024*1024; //1024 байт = 1 КБ, 1024 КБ = 1 МБ
    @Value("${spring.jpa.properties.hibernate.jdbc.batch-size:100}")
    private int batchSize;
    @Value("${csv.student.dataStartRowInStudentCsv:2}")
    private int dataStartRowInStudentCsv;

    private final StudentJdbcDao studentJdbcDao;
    private final PassportJdbcDao passportJdbcDao;
    private final TranscriptJdbcDao transcriptJdbcDao;
    private final StudentCriteriaDao studentCriteriaDao;

    @Transactional
    public ResponseEntity<StudentResponseDto> createStudent(StudentRequestDto requestDto){

        //Создаём пасспорт через маппер и синхронизируем с БД методом passportRepository.save()
        Passport passport = passportMapper.toEntity(requestDto.getPassport());

        //Создаём student и привязываем паспорт
        Student student = studentMapper.toEntity(requestDto);
        student.setPassport(passport);
        passport.setStudent(student);

        //Создаём транскрипты и связываем их со студентом
        List<Transcript> transcripts = requestDto.getTranscripts().stream().map(dto ->
        {
            Transcript t = transcriptMapper.toEntity(dto);
            t.setStudent(student);
            return t;
        })
                .collect(Collectors.toList());
        student.setTranscripts(transcripts);

        Student savedStudent = studentRepository.save(student);
        return ResponseEntity.status(HttpStatus.CREATED).body(studentMapper.toResponseDto(savedStudent));
    }


    public ResponseEntity<StudentResponseDto> getStudent(Long id){
        Student student = studentRepository.findStudentById(id)
                .orElseThrow(() -> new EntityNotFoundException("Student not found with id:" + id));
        return ResponseEntity.ok(studentMapper.toResponseDto(student));
    }

    @Transactional
    public ResponseEntity<StudentResponseDto> updateStudent(Long id, StudentRequestDto requestDto){

        Student existingStudent = studentRepository.findStudentById(id)
                .orElseThrow(() -> new EntityNotFoundException("Student not found with id: " + id));

        //Обновляем passport
        Passport passport = existingStudent.getPassport();
        if (passport == null) {
            passport = new Passport();
        } else{
            passportMapper.updateEntity(passport, requestDto.getPassport());
        }
        existingStudent.setPassport(passport);

        //Обновляем основные поля студента из DTO с помощью MapStruct
        studentMapper.updateEntity(existingStudent, requestDto);

        //Обновляем transcripts
        existingStudent.getTranscripts().clear();
        List<Transcript> newTranscripts = requestDto.getTranscripts().stream()
                .map(dto -> {
                    Transcript t = new Transcript();
                    t.setSubject(dto.getSubject());
                    t.setGrade(dto.getGrade());
                    t.setStudent(existingStudent);
                    return t;
                })
                .collect(Collectors.toList());
        existingStudent.getTranscripts().addAll(newTranscripts);

        Student updated = studentRepository.save(existingStudent);
        return ResponseEntity.ok(studentMapper.toResponseDto(updated));
    }


    @Transactional
    public ResponseEntity<Map<String, String>> deleteStudent(Long id) {
        if (!studentRepository.existsById(id)) {
            throw new EntityNotFoundException("Student not found with id: " + id);
        }
        studentRepository.deleteById(id);
        return ResponseEntity.ok(Map.of("status", "Пользователь с id " + id + " успешно удалён"));
    }


    @Transactional
    public ResponseEntity<Map<String, String>> uploadAvatar(Long id, MultipartFile file){

        try {
            if (file.isEmpty()){
                return ResponseEntity.badRequest().body(Map.of("error", "Файл аватара пустой"));

            }

            if (file.getSize() > MAX_AVATAR_SIZE){
                return ResponseEntity.badRequest().body(Map.of("error", "Размер аватара не должен превышать 5 МБ"));
            }

            Student student = studentRepository.findStudentById(id)
                    .orElseThrow(() ->
                            new EntityNotFoundException("Студент с id " + id + " не найден"));

            student.setAvatar(file.getBytes());

            studentRepository.save(student);
            return ResponseEntity.ok(Map.of("status", "Аватарка успешно загружена для студента с id " + id));
        } catch (EntityNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
        }
    }

    @Transactional
    public ResponseEntity<byte[]> getAvatar(Long id){
        Student student = studentRepository.findStudentById(id)
                .orElseThrow(() -> new EntityNotFoundException("Студент с id " + id + " не найден"));
        if (student.getAvatar() == null){
           throw new EntityNotFoundException("Аватар отсутствует у студента с id " + id);
        }
        return ResponseEntity.ok().
                contentType(MediaType.IMAGE_JPEG).
                header(
                    HttpHeaders.CONTENT_DISPOSITION,
                    "arrachment; filename=\"avatar_" + id + ".jpg\""
                )
                .body(student.getAvatar());

    }



    @Transactional
    public ResponseEntity<Map<String, Object>> generateStudents(int numberOfStudents){
        try {
            int numberOfCreatedStudents = 0;
            if(numberOfStudents < 0){
                return ResponseEntity.badRequest().body(Map.of("error", "В запросе на генерацию отрицательное число"));
            }
            if(numberOfStudents == 0){
                return ResponseEntity.badRequest().body(Map.of("error", "В запросе на генерацию нуль"));
            }
            Faker faker = new Faker(new Locale("ru"));
            Random random = new Random();
            List<Student> studentsBatch = new ArrayList<>(batchSize);
            long time = System.currentTimeMillis();

            for(int i = 0; i < numberOfStudents; i++){

                studentsBatch.add(createRandomStudent(faker, random));

                if(studentsBatch.size() == batchSize){
                    studentRepository.saveAll(studentsBatch);
                    studentRepository.flush();
                    numberOfCreatedStudents += studentsBatch.size();
                    studentsBatch.clear();
                }
            }
            if(!studentsBatch.isEmpty()){
                studentRepository.saveAll(studentsBatch);
                studentRepository.flush();
                numberOfCreatedStudents += studentsBatch.size();
            }


            time = System.currentTimeMillis() - time;
            return ResponseEntity.ok(Map.of("status", "Generated " + numberOfCreatedStudents + " students",
                    "executionTimeMs", time));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private List<Student> createRandomStudentList(int numberOfStudents){
        List<Student> studentList = new ArrayList<>();
        Faker faker = new Faker(new Locale("ru"));
        Random random = new Random();
        for(int i = 0; i < numberOfStudents; i++){
            studentList.add(createRandomStudent(faker, random));
        }
        return studentList;
    }
    private Student createRandomStudent(Faker faker, Random random){

        Student student = new Student();

        student.setFirstName(faker.name().firstName());
        student.setLastName(faker.name().lastName());
        student.setEmail(UUID.randomUUID() + faker.internet().emailAddress());
        student.setEnrollmentDate(faker.timeAndDate().birthday());

        Passport passport = createRandomPassport(faker);
        student.setPassport(passport);
        passport.setStudent(student);

        //От трёх до восьми оценок
        int transcriptsCount = faker.random().nextInt(3, 8);
        List<Transcript> transcripts = new ArrayList<>();
        for(int i = 0; i < transcriptsCount; i++){
            Transcript transcript = createRandomTranscript(faker);
            transcripts.add(transcript);
            transcript.setStudent(student);
        }
        student.setTranscripts(transcripts);

        //Случайное добавление аватара
        if(random.nextBoolean()){

            try {
                ClassPathResource resource = new ClassPathResource("schakal.jpg");
                byte[] avatar = resource.getInputStream().readAllBytes();
                student.setAvatar(avatar);
            } catch (IOException e) {
                throw new RuntimeException("Ошибка при присвоении аватара случайному студенту", e);
            }

        }


        return student;
    }
    private Passport createRandomPassport(Faker faker){

        Passport passport = new Passport();

        passport.setPassportNumber(faker.bothify("#### ######"));
        passport.setIssueDate(faker.timeAndDate().birthday());

        return passport;
    }
    private Transcript createRandomTranscript(Faker faker){

        Transcript transcript = new Transcript();

        transcript.setSubject(faker.educator().course());
        transcript.setGrade(faker.random().nextInt(1, 5));

        return transcript;
    }

    @Transactional
    public ResponseEntity<Map<String, Object>> generateStudentsWithJdbcBatchUpdate(int numberOfStudents){
        try {
            if(numberOfStudents <= 0){
                return ResponseEntity.badRequest().body(Map.of("error", "В запросе число студентов <= 0"));
            }

            Long time = System.currentTimeMillis();

            List<Student> students = createRandomStudentList(numberOfStudents);
            List<Long> studentIds = studentJdbcDao.getStudentIdList(numberOfStudents);
            List<Long> passportIds = passportJdbcDao.getPassportIdList(numberOfStudents);
            List<Passport> passports = new ArrayList<>(numberOfStudents);
            List<Long> transcriptIds = new ArrayList<>();
            List<Transcript> transcripts = new ArrayList<>();


            for(int i = 0; i < students.size(); i++){

                students.get(i).setId(studentIds.get(i));

                passports.add(students.get(i).getPassport());
                passports.get(i).setId(passportIds.get(i));

                transcripts.addAll(students.get(i).getTranscripts());
            }

            transcriptIds.addAll(transcriptJdbcDao.getTranscriptIdList(transcripts.size()));
            for(int i = 0; i < transcriptIds.size(); i++){
                transcripts.get(i).setId(transcriptIds.get(i));
            }

            studentJdbcDao.studentBatchCreate(students);
            passportJdbcDao.passportBatchCreate(passports);
            transcriptJdbcDao.createTranscripts(transcripts);

            time = System.currentTimeMillis() - time;
            return ResponseEntity.ok(Map.of("status", "Generated " + students.size() + " students",
                    "executionTimeMs", time));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }


    }

    @Transactional
    public StudentPageResponse findAll(String name,
                                       String email,
                                       LocalDate from,
                                       LocalDate to,
                                       Pageable pageable)
    {
        String nameFilter = stringOrNull(name);
        if (nameFilter != null){
            nameFilter = "%" + nameFilter.toLowerCase() + "%";
        }
        String emailFilter = stringOrNull(email);
        if (emailFilter != null){
            emailFilter = emailFilter.toLowerCase();
        }

        Page<Student> page = studentRepository.search(
                nameFilter, emailFilter, from, to, pageable
        );

        Page<StudentResponseWithoutAvatar> dtoPage = page.map(studentMapper::toResponseWithoutAvatarDTO);
        return new StudentPageResponse(dtoPage.getContent(),
                dtoPage.getNumber(),
                dtoPage.getTotalPages(),
                dtoPage.getTotalElements());
    }
    private String stringOrNull(String str){
        return (str == null || str.isBlank()) ? null : str.trim();
    }

    @Transactional
    public StudentPageResponse findAllWithCriteria(String name,
                                                   String email,
                                                   LocalDate from,
                                                   LocalDate to,
                                                   Pageable pageable){
        Page<Student> page = studentCriteriaDao.search(name, email, from, to, pageable);
        Page<StudentResponseWithoutAvatar> dtoPage = page.map(studentMapper::toResponseWithoutAvatarDTO);
        return new StudentPageResponse(dtoPage.getContent(),
                dtoPage.getNumber(),
                dtoPage.getTotalPages(),
                dtoPage.getTotalElements());
    }

    @Transactional
    public StudentPageResponse findAllWithSpec(Specification<Student> spec, Pageable pageable){
        Page<Student> page = studentRepository.findAll(spec, pageable);
        Page<StudentResponseWithoutAvatar> dtoPage = page.map(studentMapper::toResponseWithoutAvatarDTO);
        return new StudentPageResponse(dtoPage.getContent(),
                dtoPage.getNumber(),
                dtoPage.getTotalPages(),
                dtoPage.getTotalElements());

    }

    @Transactional
    public ResponseEntity<byte[]> exportPageToExcel(Specification<Student> spec, Pageable pageable)
    {

        Page<Student> page = studentRepository.findAll(spec, pageable);
        byte[] excelBytes = generateExcel(page.getContent().stream().toList());

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"students.xlsx\"")
                .body(excelBytes);
    }


    private byte[] generateExcel(List<Student> students){
        try(XSSFWorkbook workbook = new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()){

            Sheet sheet = workbook.createSheet("Студенты");

            Row header = sheet.createRow(0);
            String[] columns = {"ID", "ФИО", "Email", "Дата зачисления", "Номер паспорта", "Количество транскриптов"};
            for(int i = 0; i < columns.length; i++){
                Cell cell = header.createCell(i);
                cell.setCellValue(columns[i]);
            }


            int studentRowIndex = 1;
            for (Student s : students){
                Row studentRow = sheet.createRow(studentRowIndex++);

                studentRow.createCell(0).setCellValue(s.getId() != null ? s.getId() : 0);
                studentRow.createCell(1).setCellValue(
                        (s.getFirstName() != null ? s.getFirstName() : "") + " " +
                        (s.getLastName() != null ? s.getLastName() : "")
                );
                studentRow.createCell(2).setCellValue(s.getEmail() != null ? s.getEmail() : "");
                studentRow.createCell(3).setCellValue(s.getEnrollmentDate() != null ? s.getEnrollmentDate().toString() : "");
                studentRow.createCell(4).setCellValue(s.getPassport() != null && s.getPassport().getPassportNumber() != null ?
                        s.getPassport().getPassportNumber() : "");
                studentRow.createCell(5).setCellValue(s.getTranscripts() != null ? s.getTranscripts().size() : 0);
            }

            for (int i = 0; i < columns.length; i++) {
                sheet.autoSizeColumn(i);
                //Не все столбцы достаточно широкие, вручную расширяем их
                sheet.setColumnWidth(i, sheet.getColumnWidth(i) + 1024);
            }

            workbook.write(out);
            return out.toByteArray();

        }catch (IOException e){
            throw new RuntimeException("Erore Excel students page generation", e);
        }
        }



    @Transactional
    public ResponseEntity<byte[]> exportPageToPdf(Specification<Student> spec, Pageable pageable)
    {

        Page<Student> page = studentRepository.findAll(spec, pageable);
        byte[] pdfBytes = generatePdf(page.getContent().stream().toList());

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"students.pdf\"")
                .body(pdfBytes);
    }
    private byte[] generatePdf(List<Student> students){

        try(ByteArrayOutputStream out = new ByteArrayOutputStream()){
            Document document = new Document(PageSize.A4);
            PdfWriter.getInstance(document, out);
            document.open();

            //Заголовок
            Font titleFont = new Font(Font.HELVETICA, 16, Font.BOLD);
            Paragraph title = new Paragraph("Отчёт по студентам", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);

            //Таблица
            PdfPTable table = new PdfPTable(6);

            //Заголовки
            Font headerFont = new Font(Font.HELVETICA, 14, Font.BOLD);
            String [] headers = {"ID", "ФИО", "Email", "Дата зачисления", "Номер паспорта", "Количество транскриптов"};
            for(String h : headers){
                PdfPCell cell = new PdfPCell(new Phrase(h, headerFont));
                table.addCell(cell);
            }
            table.setHeaderRows(1);

            Font cellFont = new Font(Font.HELVETICA, 10);
            for(Student s : students){
                table.addCell(new Phrase(String.valueOf((s.getId() != null ? s.getId() : 0)), cellFont));
                table.addCell(new Phrase((s.getFirstName() != null ? s.getFirstName() : "") + " " +
                        (s.getLastName() != null ? s.getLastName() : ""), cellFont));
                table.addCell(new Phrase(s.getEmail() != null ? s.getEmail() : "", cellFont));
                table.addCell(new Phrase(s.getEnrollmentDate() != null ? s.getEnrollmentDate().toString() : "", cellFont));
                table.addCell(new Phrase(s.getPassport() != null && s.getPassport().getPassportNumber() != null ?
                        s.getPassport().getPassportNumber() : "", cellFont));
                table.addCell(new Phrase(String.valueOf(s.getTranscripts() != null ? s.getTranscripts().size() : 0), cellFont));
            }

            document.add(table);
            document.close();

            return out.toByteArray();

        }catch (Exception e){
            throw new RuntimeException("Erore PDF students page generation", e);
        }
    }


    @Transactional
    public CsvUploadResponse getStudentsFromCsv(MultipartFile csvFile){
        if(csvFile == null || csvFile.isEmpty()){
            throw new IllegalArgumentException("CSV file is empty");
        }
        List<CsvRowError> errors = new ArrayList<>();
        List<Student> students = new ArrayList<>();
        int rowNumber = dataStartRowInStudentCsv; // 1- заголовок, данные начинаются со вторйо строки

        try(Reader reader = new BufferedReader(new InputStreamReader(csvFile.getInputStream(), StandardCharsets.UTF_8))){

            CsvToBean<StudentCsvDto> csvToBean = new CsvToBeanBuilder<StudentCsvDto>(reader)
                    .withType(StudentCsvDto.class)
                    .withSeparator(';')
                    .withIgnoreLeadingWhiteSpace(true)
                    .withThrowExceptions(true)
                    .build();

            List<StudentCsvDto> parsedStudents = csvToBean.parse();

            //Построчная обработка
            for(StudentCsvDto dto : parsedStudents){

                //Валидация строк
                List<String> rowErrors = validateCsvStudentRow(dto);
                if(!rowErrors.isEmpty()){
                    for(String msg : rowErrors){
                        errors.add(new CsvRowError(rowNumber, msg));
                    }
                    rowNumber++;
                    continue;
                }

                //Маппинг из DTO в Entity
                try{
                    Student student = studentCsvMapper.toEntity(dto);
                    students.add(student);
                } catch(Exception e){
                    errors.add(new CsvRowError(rowNumber, "Ошибка преобразования: " + e.getMessage()));
                }

                if(!csvToBean.getCapturedExceptions().isEmpty()){
                    for(var ex : csvToBean.getCapturedExceptions()){
                        errors.add(new CsvRowError((int)ex.getLineNumber(), ex.getMessage()));
                    }
                }



                rowNumber++;
            }

        } catch(Exception e){
            errors.add(new CsvRowError(rowNumber, "Ошибка преобразования: " + e.getMessage()));
        }

        //Сохраняем валидных студентов
        if(!students.isEmpty()){
            studentRepository.saveAll(students);
        }

        return new CsvUploadResponse(students.size(), errors);

    }

    private List<String> validateCsvStudentRow(StudentCsvDto dto){
        List<String> errors = new ArrayList<>();

        if(dto.getName() == null || dto.getName().isBlank()){
            errors.add("Name is null or empty");
        }else if(dto.getName().trim().split("\\s+").length < 2){
            errors.add("Need first name and last name");
        }

        if(dto.getEmail() == null || !dto.getEmail().matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$")){
            errors.add("Invalid email format: '" + dto.getEmail() + "'");
        }

        if(dto.getEnrollmentDate() == null){
            errors.add("Need enrollment date");
        }else if(dto.getEnrollmentDate().isAfter(LocalDate.now())){
            errors.add("Enrollment date from future");
        }

        if(dto.getPassportNumber() == null || dto.getPassportNumber().isBlank()){
            errors.add("Passport number is empty");
        }

        if(dto.getPassportIssueDate() == null){
            errors.add("Passport Issue Date is Empty");
        }else if(dto.getPassportIssueDate().isAfter(LocalDate.now())) {
            errors.add("Passport Issue Date from future");
        }

        return errors;
    }
}
