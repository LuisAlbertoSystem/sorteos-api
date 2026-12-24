package com.lecherazo.sorteosapi.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/** Envío real del correo, en un hilo aparte. Un fallo de SMTP solo se registra en el log. */
@Component
public class EnvioCorreo {

    private static final Logger log = LoggerFactory.getLogger(EnvioCorreo.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String usuarioSmtp;

    public EnvioCorreo(ObjectProvider<JavaMailSender> mailSender, @Value("${spring.mail.username:}") String usuarioSmtp) {
        this.mailSender = mailSender;
        this.usuarioSmtp = usuarioSmtp;
    }

    public boolean configurado() {
        return usuarioSmtp != null && !usuarioSmtp.isBlank() && mailSender.getIfAvailable() != null;
    }

    @Async
    public void enviar(String destinatario, String asunto, String cuerpo) {
        if (!configurado()) {
            log.info("Correo no enviado (MAIL_USERNAME vacío). Para: {} | Asunto: {}", destinatario, asunto);
            return;
        }
        try {
            SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setFrom(usuarioSmtp);
            mensaje.setTo(destinatario);
            mensaje.setSubject(asunto);
            mensaje.setText(cuerpo);
            mailSender.getObject().send(mensaje);
        } catch (Exception e) {
            log.warn("No se pudo enviar el correo «{}» a {}: {}", asunto, destinatario, e.getMessage());
        }
    }
}
