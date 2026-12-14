package com.grupo06.cajaahorro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CierreDiarioResponse(LocalDate fecha, BigDecimal debe, BigDecimal haber) {}
